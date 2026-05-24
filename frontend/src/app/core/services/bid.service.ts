import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { Bid, PlaceBidRequest } from '../models/bid.model';

@Injectable({ providedIn: 'root' })
export class BidService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/bids`;

  listByAuction(auctionId: string): Observable<Bid[]> {
    return this.http.get<Bid[]>(this.baseUrl, { params: { auctionId } });
  }

  place(request: PlaceBidRequest): Observable<Bid> {
    return this.http.post<Bid>(this.baseUrl, request);
  }
}
