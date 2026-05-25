import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { AuthService } from '../../../core/auth/auth.service';
import { AuctionService } from '../../../core/services/auction.service';
import { PermissionsPanelComponent } from '../../../shared/permissions-panel/permissions-panel.component';

@Component({
  selector: 'app-auction-create',
  imports: [ReactiveFormsModule, RouterLink, PermissionsPanelComponent],
  templateUrl: './auction-create.component.html',
  styleUrl: './auction-create.component.scss',
})
export class AuctionCreateComponent {
  private readonly fb = inject(FormBuilder);
  private readonly auctionService = inject(AuctionService);
  private readonly router = inject(Router);
  protected readonly auth = inject(AuthService);

  protected readonly submitting = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly form = this.fb.nonNullable.group({
    title: ['', [Validators.required, Validators.maxLength(120)]],
    description: [''],
    startingPrice: [100, [Validators.required, Validators.min(0.01)]],
    minBidIncrement: [1, [Validators.required, Validators.min(0.01)]],
    reservePrice: [''],
    endsAt: [''],
  });

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.submitting.set(true);
    this.error.set(null);
    const value = this.form.getRawValue();
    const endsAt = value.endsAt ? new Date(value.endsAt).toISOString() : undefined;
    const reservePrice =
      value.reservePrice !== '' && value.reservePrice != null
        ? Number(value.reservePrice)
        : undefined;

    this.auctionService
      .create({
        title: value.title,
        description: value.description || undefined,
        startingPrice: value.startingPrice,
        minBidIncrement: value.minBidIncrement,
        reservePrice,
        endsAt,
      })
      .subscribe({
        next: (auction) => {
          void this.router.navigate(['/auctions', auction.id]);
        },
        error: (err) => {
          this.error.set(err?.error?.message ?? 'Could not create auction. You need the SELLER role.');
          this.submitting.set(false);
        },
      });
  }
}
