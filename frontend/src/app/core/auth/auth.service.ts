import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import type Keycloak from 'keycloak-js';

import { environment } from '../../../environments/environment';

const SESSION_KEY = 'bidflow.session';

interface TokenResponse {
  access_token: string;
  refresh_token?: string;
  id_token?: string;
  expires_in: number;
  token_type: string;
}

interface StoredSession {
  accessToken: string;
  refreshToken?: string;
  idToken?: string;
  expiresAt: number;
}

interface JwtPayload {
  sub?: string;
  preferred_username?: string;
  realm_access?: { roles?: string[] };
  resource_access?: Record<string, { roles?: string[] }>;
  exp?: number;
  iat?: number;
  sid?: string;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  private keycloak: Keycloak | null = null;
  private initPromise: Promise<void> | null = null;

  readonly initError = signal<string | null>(null);
  readonly ready = signal(false);
  private readonly authTick = signal(0);

  readonly authenticated = computed(() => {
    this.authTick();
    return !!this.keycloak?.authenticated;
  });

  readonly username = computed(() => {
    this.authTick();
    return (this.keycloak?.tokenParsed?.['preferred_username'] as string | undefined) ?? null;
  });

  readonly userId = computed(() => {
    this.authTick();
    return (this.keycloak?.tokenParsed?.sub as string | undefined) ?? null;
  });

  readonly realmRoles = computed(() => {
    this.authTick();
    return (this.keycloak?.tokenParsed?.['realm_access'] as { roles?: string[] } | undefined)?.roles ?? [];
  });

  get instance(): Keycloak {
    if (!this.keycloak) {
      throw new Error('Keycloak is not initialized yet');
    }
    return this.keycloak;
  }

  hasRealmRole(...roles: string[]): boolean {
    const userRoles = this.realmRoles();
    return roles.some((role) => userRoles.includes(role));
  }

  /** Restore a previous session from storage — no redirect to Keycloak. */
  init(): Promise<void> {
    if (!this.initPromise) {
      this.initPromise = this.runInit();
    }
    return this.initPromise;
  }

  /** Restore a previous session from storage — no redirect to Keycloak. */
  private async runInit(): Promise<void> {
    this.initError.set(null);

    try {
      await this.ensureKeycloakInstance();
      const stored = this.loadStoredSession();
      if (stored && stored.expiresAt > Date.now()) {
        await this.bootstrapKeycloak(stored.accessToken, stored.refreshToken, stored.idToken);
      } else {
        this.clearStoredSession();
        await this.bootstrapKeycloak();
      }
    } catch (error) {
      const message = error instanceof Error ? error.message : 'Session restore failed';
      this.initError.set(message);
      console.error('Auth init failed', error);
    } finally {
      this.bumpAuthState();
      this.ready.set(true);
    }
  }

  /** Sign in with username/password — stays on the BidFlow UI (no Keycloak redirect). */
  async loginWithPassword(username: string, password: string): Promise<void> {
    const body = new URLSearchParams({
      grant_type: 'password',
      client_id: environment.keycloak.clientId,
      username: username.trim(),
      password,
    });

    const headers = new HttpHeaders({ 'Content-Type': 'application/x-www-form-urlencoded' });

    let tokens: TokenResponse;
    try {
      tokens = await firstValueFrom(
        this.http.post<TokenResponse>(environment.keycloak.tokenUrl, body.toString(), { headers })
      );
    } catch (error: unknown) {
      const err = error as { error?: { error_description?: string; error?: string }; message?: string };
      const description =
        err.error?.error_description ??
        err.error?.error ??
        err.message ??
        'Invalid username or password';
      throw new Error(description);
    }

    await this.applyTokens(tokens);
  }

  async ensureToken(minValiditySeconds = 30): Promise<boolean> {
    if (!this.keycloak?.authenticated) {
      return false;
    }
    try {
      await this.keycloak.updateToken(minValiditySeconds);
      if (this.keycloak.token) {
        this.persistCurrentSession();
      }
      return true;
    } catch {
      return false;
    }
  }

  logout(): void {
    this.clearStoredSession();
    if (this.keycloak) {
      this.keycloak.clearToken?.();
      (this.keycloak as Keycloak & { authenticated: boolean }).authenticated = false;
    }
    this.bumpAuthState();
    void this.router.navigate(['/login']);
  }

  statusLabel(): string {
    return this.authenticated() ? 'Signed in' : 'Guest';
  }

  private async applyTokens(tokens: TokenResponse): Promise<void> {
    this.storeSessionFromResponse(tokens);
    await this.ensureKeycloakInstance();

    if (this.keycloak!.didInitialize) {
      this.assignTokensToKeycloak(tokens.access_token, tokens.refresh_token, tokens.id_token);
      this.keycloak!.onAuthSuccess?.();
    } else {
      await this.bootstrapKeycloak(tokens.access_token, tokens.refresh_token, tokens.id_token);
    }

    this.bumpAuthState();
  }

  /** Call keycloak.init() at most once per Keycloak instance. */
  private async bootstrapKeycloak(
    accessToken?: string,
    refreshToken?: string,
    idToken?: string
  ): Promise<void> {
    if (this.keycloak!.didInitialize) {
      if (accessToken) {
        this.assignTokensToKeycloak(accessToken, refreshToken, idToken);
        this.keycloak!.onAuthSuccess?.();
      }
      return;
    }

    if (accessToken && refreshToken) {
      await this.keycloak!.init({
        token: accessToken,
        refreshToken,
        idToken,
        checkLoginIframe: false,
      });
    } else {
      await this.keycloak!.init({ checkLoginIframe: false });
    }
  }

  /** Update tokens without calling init() again (Keycloak allows init only once). */
  private assignTokensToKeycloak(
    accessToken: string,
    refreshToken?: string,
    idToken?: string
  ): void {
    const kc = this.keycloak!;
    const parsed = decodeJwt(accessToken) as JwtPayload;

    kc.token = accessToken;
    kc.tokenParsed = parsed as Keycloak['tokenParsed'];
    kc.authenticated = true;
    kc.subject = parsed.sub;
    kc.realmAccess = parsed.realm_access as Keycloak['realmAccess'];
    kc.resourceAccess = parsed.resource_access as Keycloak['resourceAccess'];

    if (refreshToken) {
      kc.refreshToken = refreshToken;
      kc.refreshTokenParsed = decodeJwt(refreshToken);
    }

    if (idToken) {
      kc.idToken = idToken;
      kc.idTokenParsed = decodeJwt(idToken);
    }
  }

  private async ensureKeycloakInstance(): Promise<void> {
    if (this.keycloak) {
      return;
    }
    const { default: Keycloak } = await import('keycloak-js');
    const keycloakUrl = environment.keycloak.url.startsWith('/')
      ? `${window.location.origin}${environment.keycloak.url}`
      : environment.keycloak.url;
    this.keycloak = new Keycloak({
      url: keycloakUrl,
      realm: environment.keycloak.realm,
      clientId: environment.keycloak.clientId,
    });
    this.keycloak.onAuthSuccess = () => this.bumpAuthState();
    this.keycloak.onAuthLogout = () => this.bumpAuthState();
    this.keycloak.onAuthRefreshSuccess = () => {
      this.persistCurrentSession();
      this.bumpAuthState();
    };
    this.keycloak.onTokenExpired = () => this.bumpAuthState();
  }

  private storeSessionFromResponse(tokens: TokenResponse): void {
    const expiresAt = Date.now() + tokens.expires_in * 1000 - 15_000;
    const session: StoredSession = {
      accessToken: tokens.access_token,
      refreshToken: tokens.refresh_token,
      idToken: tokens.id_token,
      expiresAt,
    };
    sessionStorage.setItem(SESSION_KEY, JSON.stringify(session));
  }

  private persistCurrentSession(): void {
    if (!this.keycloak?.token) {
      return;
    }
    const payload = this.keycloak.tokenParsed as JwtPayload | undefined;
    const expiresAt = payload?.exp ? payload.exp * 1000 - 15_000 : Date.now() + 300_000;
    const session: StoredSession = {
      accessToken: this.keycloak.token,
      refreshToken: this.keycloak.refreshToken,
      idToken: this.keycloak.idToken,
      expiresAt,
    };
    sessionStorage.setItem(SESSION_KEY, JSON.stringify(session));
  }

  private loadStoredSession(): StoredSession | null {
    const raw = sessionStorage.getItem(SESSION_KEY);
    if (!raw) {
      return null;
    }
    try {
      return JSON.parse(raw) as StoredSession;
    } catch {
      return null;
    }
  }

  private clearStoredSession(): void {
    sessionStorage.removeItem(SESSION_KEY);
  }

  private bumpAuthState(): void {
    this.authTick.update((n) => n + 1);
  }
}

function decodeJwt(token: string): Record<string, unknown> {
  const part = token.split('.')[1];
  const base64 = part.replace(/-/g, '+').replace(/_/g, '/');
  return JSON.parse(atob(base64)) as Record<string, unknown>;
}
