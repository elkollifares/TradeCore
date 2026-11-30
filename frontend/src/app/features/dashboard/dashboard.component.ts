import {DatePipe, DecimalPipe} from '@angular/common';
import {HttpErrorResponse} from '@angular/common/http';
import {Component, DestroyRef, inject} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {MatProgressSpinnerModule} from '@angular/material/progress-spinner';
import {MatTabsModule} from '@angular/material/tabs';
import {finalize, forkJoin, timeout, TimeoutError} from 'rxjs';
import {AuthService} from '../../core/auth.service';
import {ExecutionSocket} from '../../core/execution-socket.service';
import {accountReference, instrumentSymbol} from '../../core/display-labels';
import {Account, AccountReference, Instrument, Order, Position} from '../../core/models';
import {TradeCoreApi} from '../../core/tradecore-api.service';
import {AssistantComponent} from '../assistant/assistant.component';
import {OrderTicketComponent} from '../orders/order-ticket.component';
import {PerformanceComponent} from '../performance/performance.component';
import {PortfolioComponent} from '../portfolio/portfolio.component';
import {RiskComponent} from '../risk/risk.component';
import {SettlementsComponent} from '../settlements/settlements.component';
import {MarketChartComponent} from './market-chart.component';

@Component({
  selector: 'tc-dashboard',
  standalone: true,
  imports: [DatePipe, DecimalPipe, MatTabsModule, MatProgressSpinnerModule, AssistantComponent,
    OrderTicketComponent, PortfolioComponent, RiskComponent, SettlementsComponent, PerformanceComponent, MarketChartComponent],
  template: `
    <div class="app-shell">
      <header class="topbar">
        <div class="logo"><span class="logo-mark">TC</span><div><strong>TradeCore</strong><small>Distributed Trading Platform</small></div></div>
        <div class="system-state"><i></i> Simulation online <span>{{notifications}} live executions</span></div>
        <button class="avatar" (click)="logout()">Log out</button>
      </header>
      <main>
        @if (loading) {
          <div class="loading"><mat-spinner diameter="36"/><span>Loading live service data…</span></div>
        } @else if (error) {
          <div class="notice error">{{error}} <button class="text-button" (click)="load()">Retry</button></div>
        } @else {
          <section class="hero">
            <div><span class="eyebrow">TRADING DESK</span><h1>Trading overview</h1><p>Orders, positions and controls across the distributed simulation.</p></div>
            <div class="hero-metric"><span>Available cash</span><strong>{{totalAvailable | number:'1.2-2'}}</strong><small>{{totalReserved | number:'1.2-2'}} reserved</small></div>
          </section>
          <div class="primary-grid"><tc-order-ticket [accounts]="accounts" [instruments]="instruments" (created)="orderCreated($event)"/><tc-market-chart/></div>
          <tc-portfolio [accounts]="accounts" [instruments]="instruments" [positions]="positions"/>
          <section class="panel workspace"><mat-tab-group animationDuration="150ms">
            <mat-tab label="Orders"><div class="tab-body"><table>
              <thead><tr><th>Created</th><th>Account</th><th>Instrument</th><th>Side</th><th>Type</th><th class="right">Qty</th><th class="right">Filled</th><th>Status</th><th></th></tr></thead>
              <tbody>@for (order of orders; track order.id) {<tr>
                <td>{{order.createdAt | date:'shortTime'}}</td><td>{{accountLabel(order.accountId)}}</td><td>{{instrumentLabel(order.instrumentId)}}</td><td><span class="side" [class.sell]="order.side === 'SELL'">{{order.side}}</span></td>
                <td>{{order.type}} @if (order.limitPrice) {<small>&#64; {{order.limitPrice}}</small>}</td><td class="right">{{order.quantity}}</td>
                <td class="right">{{order.filledQuantity}}</td><td><span class="status" [class.good]="order.status === 'FILLED'">{{order.status}}</span></td>
                <td class="right">@if (order.status === 'ACCEPTED' || order.status === 'PARTIALLY_FILLED') {<button class="text-button danger" (click)="cancel(order)">Cancel</button>}</td>
              </tr>} @empty {<tr><td colspan="9" class="empty">No orders submitted</td></tr>}</tbody>
            </table></div></mat-tab>
            <mat-tab label="Risk"><div class="tab-body"><tc-risk [accountReferences]="accountReferences" [instruments]="instruments"/></div></mat-tab>
            <mat-tab label="Settlement"><div class="tab-body"><tc-settlements/></div></mat-tab>
            <mat-tab label="Performance"><div class="tab-body"><tc-performance/></div></mat-tab>
            <mat-tab>
              <ng-template mat-tab-label>
                <span class="ai-tab-label" aria-label="AI Assistant">
                  <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9 3h6v2h-2v2h4a3 3 0 0 1 3 3v7a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3v-7a3 3 0 0 1 3-3h4V5H9V3Zm-2 6a1 1 0 0 0-1 1v7a1 1 0 0 0 1 1h10a1 1 0 0 0 1-1v-7a1 1 0 0 0-1-1H7Zm2 3a1.5 1.5 0 1 1 0 3 1.5 1.5 0 0 1 0-3Zm6 0a1.5 1.5 0 1 1 0 3 1.5 1.5 0 0 1 0-3Z"/></svg>
                  AI Assistant
                </span>
              </ng-template>
              <div class="tab-body"><tc-assistant/></div>
            </mat-tab>
          </mat-tab-group></section>
        }
      </main>
    </div>
  `
})
export class DashboardComponent {
  readonly auth = inject(AuthService);
  private readonly api = inject(TradeCoreApi);
  private readonly socket = inject(ExecutionSocket);
  private readonly destroyRef = inject(DestroyRef);
  accounts: Account[] = [];
  accountReferences: AccountReference[] = [];
  instruments: Instrument[] = [];
  positions: Position[] = [];
  orders: Order[] = [];
  loading = true;
  error = '';
  notifications = 0;

  get totalAvailable() { return this.accounts.reduce((total, account) => total + account.availableCash, 0); }
  get totalReserved() { return this.accounts.reduce((total, account) => total + account.reservedCash, 0); }
  accountLabel(accountId: string) { return accountReference(this.accountReferences, accountId); }
  instrumentLabel(instrumentId: string) { return instrumentSymbol(this.instruments, instrumentId); }

  ngOnInit() {
    this.load();
    this.socket.executions.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => { this.notifications++; this.refreshAccount(); });
    this.socket.connect();
  }
  ngOnDestroy() { this.socket.disconnect(); }

  load() {
    this.loading = true;
    this.error = '';
    forkJoin({accounts: this.api.accounts(), accountReferences: this.api.accountReferences(),
      instruments: this.api.instruments()})
      .pipe(timeout({first: 10_000}), finalize(() => this.loading = false))
      .subscribe({next: result => { this.accounts = result.accounts;
        this.accountReferences = result.accountReferences; this.instruments = result.instruments;
        this.refreshAccount(); },
        error: error => this.error = this.errorMessage(error)});
  }
  refreshAccount() {
    const account = this.accounts[0];
    if (!account) return;
    forkJoin({positions: this.api.positions(account.id), orders: this.api.orders(account.id), accounts: this.api.accounts()})
      .pipe(timeout({first: 10_000}))
      .subscribe({next: result => { this.positions = result.positions; this.orders = result.orders; this.accounts = result.accounts; },
        error: error => this.error = this.errorMessage(error)});
  }
  orderCreated(order: Order) { this.orders = [order, ...this.orders]; this.refreshAccount(); }
  cancel(order: Order) { this.api.cancel(order.id).pipe(timeout({first: 10_000})).subscribe({next: () => this.refreshAccount(), error: error => this.error = this.errorMessage(error)}); }
  logout() { this.socket.disconnect(); this.auth.logout(); }

  private errorMessage(error: unknown) {
    if (error instanceof TimeoutError) return 'The services did not respond within 10 seconds.';
    if (error instanceof HttpErrorResponse) {
      const body = error.error as {message?: string} | string | null;
      return typeof body === 'string' ? body : body?.message ?? `Request failed with HTTP ${error.status}.`;
    }
    return 'The gateway or a business service is unavailable.';
  }
}
