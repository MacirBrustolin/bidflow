import { Routes } from '@angular/router';

import { authGuard } from './core/auth/auth.guard';
import { optionalAuthGuard } from './core/auth/optional-auth.guard';
import { sellerGuard } from './core/auth/seller.guard';
import { AuctionListComponent } from './features/auctions/auction-list/auction-list.component';

export const routes: Routes = [
  {
    path: 'login',
    loadComponent: () =>
      import('./features/auth/login/login.component').then((m) => m.LoginComponent),
  },
  { path: '', component: AuctionListComponent, canActivate: [optionalAuthGuard] },
  {
    path: 'auctions/new',
    canActivate: [sellerGuard],
    loadComponent: () =>
      import('./features/auctions/auction-create/auction-create.component').then(
        (m) => m.AuctionCreateComponent
      ),
  },
  {
    path: 'auctions/:id/edit',
    canActivate: [sellerGuard],
    loadComponent: () =>
      import('./features/auctions/auction-edit/auction-edit.component').then(
        (m) => m.AuctionEditComponent
      ),
  },
  {
    path: 'auctions/:id',
    canActivate: [optionalAuthGuard],
    loadComponent: () =>
      import('./features/auctions/auction-detail/auction-detail.component').then(
        (m) => m.AuctionDetailComponent
      ),
  },
  {
    path: 'orders',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/orders/orders-list/orders-list.component').then(
        (m) => m.OrdersListComponent
      ),
  },
  {
    path: 'orders/:id',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/orders/order-checkout/order-checkout.component').then(
        (m) => m.OrderCheckoutComponent
      ),
  },
  {
    path: 'notifications',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/notifications/notifications-page/notifications-page.component').then(
        (m) => m.NotificationsPageComponent
      ),
  },
  { path: '**', redirectTo: '' },
];
