import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';

import { environment } from '../../../environments/environment';
import {
  Auction,
  AuctionSort,
  AuctionStatus,
  CreateAuctionRequest,
  UpdateAuctionRequest,
} from '../models/auction.model';
import { PageResponse } from '../models/page.model';

export interface AuctionListParams {
  status?: AuctionStatus;
  sellerId?: string;
  q?: string;
  watched?: boolean;
  sort?: AuctionSort;
  page?: number;
  size?: number;
}

@Injectable({ providedIn: 'root' })
export class AuctionService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/auctions`;
  private readonly publicBaseUrl = `${environment.apiUrl}/auctions/public`;

  list(params?: AuctionListParams): Observable<Auction[]> {
    return this.listPage(params).pipe(map((page) => page.content));
  }

  listPage(params?: AuctionListParams): Observable<PageResponse<Auction>> {
    const query: Record<string, string> = {};
    if (params?.status) {
      query['status'] = params.status;
    }
    if (params?.sellerId) {
      query['sellerId'] = params.sellerId;
    }
    if (params?.q) {
      query['q'] = params.q;
    }
    if (params?.watched) {
      query['watched'] = 'true';
    }
    if (params?.sort) {
      query['sort'] = params.sort;
    }
    if (params?.page != null) {
      query['page'] = String(params.page);
    }
    if (params?.size != null) {
      query['size'] = String(params.size);
    }
    return this.http.get<PageResponse<Auction>>(this.baseUrl, { params: query });
  }

  listPublicEnded(
    page = 0,
    size = 20,
    q?: string,
    sort: AuctionSort = 'NEWEST'
  ): Observable<PageResponse<Auction>> {
    const params: Record<string, string> = {
      page: String(page),
      size: String(size),
      sort,
    };
    if (q) {
      params['q'] = q;
    }
    return this.http.get<PageResponse<Auction>>(this.publicBaseUrl, { params });
  }

  get(id: string): Observable<Auction> {
    return this.http.get<Auction>(`${this.baseUrl}/${id}`);
  }

  getPublicEnded(id: string): Observable<Auction> {
    return this.http.get<Auction>(`${this.publicBaseUrl}/${id}`);
  }

  create(request: CreateAuctionRequest): Observable<Auction> {
    return this.http.post<Auction>(this.baseUrl, request);
  }

  update(id: string, request: UpdateAuctionRequest): Observable<Auction> {
    return this.http.put<Auction>(`${this.baseUrl}/${id}`, request);
  }

  start(id: string): Observable<Auction> {
    return this.http.post<Auction>(`${this.baseUrl}/${id}/start`, {});
  }

  end(id: string): Observable<Auction> {
    return this.http.post<Auction>(`${this.baseUrl}/${id}/end`, {});
  }

  toggleWatch(id: string): Observable<{ watched: boolean }> {
    return this.http.post<{ watched: boolean }>(`${this.baseUrl}/${id}/watch/toggle`, {});
  }

  watch(id: string): Observable<void> {
    return this.http.post<void>(`${this.baseUrl}/${id}/watch`, {});
  }

  unwatch(id: string): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/${id}/watch`);
  }
}
