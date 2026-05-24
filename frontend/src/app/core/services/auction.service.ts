import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { Auction, AuctionStatus, CreateAuctionRequest } from '../models/auction.model';

@Injectable({ providedIn: 'root' })
export class AuctionService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/auctions`;

  list(status?: AuctionStatus): Observable<Auction[]> {
    const params = status ? { status } : undefined;
    return this.http.get<Auction[]>(this.baseUrl, { params });
  }

  get(id: string): Observable<Auction> {
    return this.http.get<Auction>(`${this.baseUrl}/${id}`);
  }

  create(request: CreateAuctionRequest): Observable<Auction> {
    return this.http.post<Auction>(this.baseUrl, request);
  }

  start(id: string): Observable<Auction> {
    return this.http.post<Auction>(`${this.baseUrl}/${id}/start`, {});
  }

  end(id: string): Observable<Auction> {
    return this.http.post<Auction>(`${this.baseUrl}/${id}/end`, {});
  }
}
