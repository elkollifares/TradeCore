import {DecimalPipe} from '@angular/common';
import {Component, inject, Input} from '@angular/core';
import {accountReference, instrumentSymbol} from '../../core/display-labels';
import {AccountReference, Exposure, Instrument} from '../../core/models';
import {TradeCoreApi} from '../../core/tradecore-api.service';

@Component({
  selector: 'tc-risk',
  standalone: true,
  imports: [DecimalPipe],
  template: `
    <section class="panel">
      <header><div><span class="eyebrow">RISK CONTROL</span><h2>Live exposure</h2></div><button class="text-button" (click)="load()">Refresh</button></header>
      @if (error) {
        <div class="notice">Risk monitoring requires the RISK_MANAGER role.</div>
      } @else {
        <table>
          <thead><tr><th>Account</th><th>Instrument</th><th class="right">Net quantity</th><th class="right">Gross notional</th></tr></thead>
          <tbody>
            @for (exposure of exposures; track exposure.accountId + exposure.instrumentId) {
              <tr><td>{{accountLabel(exposure.accountId)}}</td><td>{{instrumentLabel(exposure.instrumentId)}}</td><td class="right">{{exposure.netQuantity}}</td><td class="right">{{exposure.grossNotional | number:'1.2-2'}}</td></tr>
            } @empty {
              <tr><td colspan="4" class="empty">No executed exposure yet</td></tr>
            }
          </tbody>
        </table>
      }
    </section>
  `
})
export class RiskComponent {
  private readonly api = inject(TradeCoreApi);
  @Input() accountReferences: AccountReference[] = [];
  @Input() instruments: Instrument[] = [];
  exposures: Exposure[] = [];
  error = false;

  ngOnInit() { this.load(); }
  load() {
    this.api.exposures().subscribe({
      next: exposures => { this.exposures = exposures; this.error = false; },
      error: () => this.error = true
    });
  }
  accountLabel(accountId: string) { return accountReference(this.accountReferences, accountId); }
  instrumentLabel(instrumentId: string) { return instrumentSymbol(this.instruments, instrumentId); }
}
