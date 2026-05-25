import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { AuctionOrder } from '../models/order.model';

@Injectable({ providedIn: 'root' })
export class OrderService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/orders`;

  list(): Observable<AuctionOrder[]> {
    return this.http.get<AuctionOrder[]>(this.baseUrl);
  }

  get(id: string): Observable<AuctionOrder> {
    return this.http.get<AuctionOrder>(`${this.baseUrl}/${id}`);
  }

  pay(id: string): Observable<AuctionOrder> {
    return this.http.post<AuctionOrder>(`${this.baseUrl}/${id}/pay`, {});
  }
}
