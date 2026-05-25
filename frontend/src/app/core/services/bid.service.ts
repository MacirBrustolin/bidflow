import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';

import { environment } from '../../../environments/environment';
import { newIdempotencyKey } from '../util/idempotency';
import { Bid, PlaceBidRequest, ProxyBidResponse } from '../models/bid.model';
import { PageResponse } from '../models/page.model';

@Injectable({ providedIn: 'root' })
export class BidService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/bids`;

  listByAuctionPage(auctionId: string, page = 0, size = 10): Observable<PageResponse<Bid>> {
    return this.http.get<PageResponse<Bid>>(this.baseUrl, {
      params: { auctionId, page: String(page), size: String(size) },
    });
  }

  listPublicByAuctionPage(auctionId: string, page = 0, size = 10): Observable<PageResponse<Bid>> {
    return this.http.get<PageResponse<Bid>>(`${this.baseUrl}/public`, {
      params: { auctionId, page: String(page), size: String(size) },
    });
  }

  /** Loads all bids (legacy); prefer paginated APIs for large histories. */
  listByAuction(auctionId: string): Observable<Bid[]> {
    return this.listByAuctionPage(auctionId, 0, 500).pipe(map((page) => page.content));
  }

  listPublicByAuction(auctionId: string): Observable<Bid[]> {
    return this.listPublicByAuctionPage(auctionId, 0, 500).pipe(map((page) => page.content));
  }

  getProxyBid(auctionId: string): Observable<ProxyBidResponse> {
    return this.http.get<ProxyBidResponse>(`${this.baseUrl}/proxy`, { params: { auctionId } });
  }

  place(request: PlaceBidRequest, idempotencyKey = newIdempotencyKey()): Observable<Bid> {
    const headers = new HttpHeaders({ 'Idempotency-Key': idempotencyKey });
    return this.http.post<Bid>(this.baseUrl, request, { headers });
  }
}
