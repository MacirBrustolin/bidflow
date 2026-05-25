import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { AuthService } from '../../../core/auth/auth.service';
import { AuctionService } from '../../../core/services/auction.service';
import { Auction } from '../../../core/models/auction.model';

@Component({
  selector: 'app-auction-edit',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './auction-edit.component.html',
  styleUrl: './auction-edit.component.scss',
})
export class AuctionEditComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly auctionService = inject(AuctionService);
  private readonly router = inject(Router);
  protected readonly auth = inject(AuthService);

  protected readonly loading = signal(true);
  protected readonly submitting = signal(false);
  protected readonly error = signal<string | null>(null);
  protected auctionId = '';

  protected readonly form = this.fb.nonNullable.group({
    title: ['', [Validators.required, Validators.maxLength(120)]],
    description: [''],
    startingPrice: [100, [Validators.required, Validators.min(0.01)]],
    minBidIncrement: [1, [Validators.required, Validators.min(0.01)]],
    reservePrice: [''],
    endsAt: [''],
  });

  ngOnInit(): void {
    this.auctionId = this.route.snapshot.paramMap.get('id') ?? '';
    void this.auth.init().then(() => this.load());
  }

  load(): void {
    this.loading.set(true);
    this.auctionService.get(this.auctionId).subscribe({
      next: (auction) => {
        if (auction.status !== 'DRAFT') {
          this.error.set('Only draft auctions can be edited.');
          this.loading.set(false);
          return;
        }
        if (
          !this.auth.hasRealmRole('ADMIN') &&
          auction.sellerId !== this.auth.userId()
        ) {
          this.error.set('You can only edit your own auctions.');
          this.loading.set(false);
          return;
        }
        this.form.patchValue({
          title: auction.title,
          description: auction.description ?? '',
          startingPrice: auction.startingPrice,
          minBidIncrement: auction.minBidIncrement ?? 1,
          reservePrice: auction.reservePrice != null ? String(auction.reservePrice) : '',
          endsAt: auction.endsAt ? toLocalDatetimeInput(auction.endsAt) : '',
        });
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(err?.error?.message ?? 'Failed to load auction.');
        this.loading.set(false);
      },
    });
  }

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
      .update(this.auctionId, {
        title: value.title,
        description: value.description || undefined,
        startingPrice: value.startingPrice,
        minBidIncrement: value.minBidIncrement,
        reservePrice,
        endsAt,
      })
      .subscribe({
        next: () => {
          void this.router.navigate(['/auctions', this.auctionId]);
        },
        error: (err) => {
          this.error.set(err?.error?.message ?? 'Could not update auction.');
          this.submitting.set(false);
        },
      });
  }
}

function toLocalDatetimeInput(iso: string): string {
  const date = new Date(iso);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}
