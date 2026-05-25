import { Component, input, output } from '@angular/core';

@Component({
  selector: 'app-pagination',
  template: `
    @if (totalPages() > 1) {
      <nav class="pagination" aria-label="Pagination">
        <button
          type="button"
          class="btn btn-ghost"
          [disabled]="page() === 0"
          (click)="goTo(page() - 1)"
        >
          Previous
        </button>
        <span class="pagination-meta">
          Page {{ page() + 1 }} of {{ totalPages() }}
          @if (totalElements() != null) {
            <span class="pagination-count">({{ totalElements() }} total)</span>
          }
        </span>
        <button
          type="button"
          class="btn btn-ghost"
          [disabled]="page() >= totalPages() - 1"
          (click)="goTo(page() + 1)"
        >
          Next
        </button>
      </nav>
    }
  `,
  styles: `
    .pagination {
      display: flex;
      align-items: center;
      justify-content: center;
      flex-wrap: wrap;
      gap: 0.75rem;
      margin-top: 1rem;
      padding-top: 0.75rem;
      border-top: 1px solid var(--border);
    }

    .pagination-meta {
      font-size: 0.9rem;
      color: var(--muted);
    }

    .pagination-count {
      color: var(--muted);
    }
  `,
})
export class PaginationComponent {
  readonly page = input.required<number>();
  readonly totalPages = input.required<number>();
  readonly totalElements = input<number | null>(null);

  readonly pageChange = output<number>();

  goTo(next: number): void {
    if (next < 0 || next >= this.totalPages()) {
      return;
    }
    this.pageChange.emit(next);
  }
}
