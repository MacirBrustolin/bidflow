import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { from, switchMap } from 'rxjs';

import { environment } from '../../../environments/environment';
import { AuthService } from '../auth/auth.service';

function isApiRequest(url: string): boolean {
  const apiPrefix = environment.apiUrl.replace(/\/$/, '');
  return url.startsWith(`${apiPrefix}/`) || url === apiPrefix || url.includes(`${apiPrefix}/`);
}

/** Guest-readable endpoints; must not send a stale JWT (gateway/services may reject invalid tokens). */
function isPublicApiRequest(url: string): boolean {
  return /\/auctions\/public(\/|\?|$)/.test(url) || /\/bids\/public(\/|\?|$)/.test(url);
}

/** Attach the Keycloak JWT to API requests. */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  if (!isApiRequest(req.url) || isPublicApiRequest(req.url)) {
    return next(req);
  }

  const auth = inject(AuthService);
  return from(auth.ensureToken()).pipe(
    switchMap(() => {
      let token: string | undefined;
      try {
        token = auth.instance.token;
      } catch {
        return next(req);
      }
      if (!token) {
        return next(req);
      }
      return next(
        req.clone({
          setHeaders: { Authorization: `Bearer ${token}` },
        })
      );
    })
  );
};
