import { Routes } from '@angular/router';

import { AuctionListComponent } from './features/auctions/auction-list/auction-list.component';

export const routes: Routes = [
  {
    path: 'login',
    loadComponent: () =>
      import('./features/auth/login/login.component').then((m) => m.LoginComponent),
  },
  { path: '', component: AuctionListComponent },
  {
    path: 'auctions/new',
    loadComponent: () =>
      import('./features/auctions/auction-create/auction-create.component').then(
        (m) => m.AuctionCreateComponent
      ),
  },
  {
    path: 'auctions/:id',
    loadComponent: () =>
      import('./features/auctions/auction-detail/auction-detail.component').then(
        (m) => m.AuctionDetailComponent
      ),
  },
  { path: '**', redirectTo: '' },
];
