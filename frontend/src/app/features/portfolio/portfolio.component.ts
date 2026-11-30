import {DecimalPipe} from '@angular/common';
import {Component, Input} from '@angular/core';
import {instrumentSymbol} from '../../core/display-labels';
import {Account, Instrument, Position} from '../../core/models';

@Component({
  selector: 'tc-portfolio',
  standalone: true,
  imports: [DecimalPipe],
  template: `
    <section class="panel">
      <header><div><span class="eyebrow">PORTFOLIO</span><h2>Balances & positions</h2></div></header>
      <div class="kpi-grid">
        @for (account of accounts; track account.id) {
          <article class="kpi">
            <span>{{account.accountNumber}}</span>
            <strong>{{account.availableCash | number:'1.2-2'}}</strong>
            <small>Available cash · {{account.reservedCash | number:'1.2-2'}} reserved</small>
          </article>
        }
      </div>
      <table>
        <thead><tr><th>Instrument</th><th class="right">Quantity</th><th class="right">Reserved</th><th class="right">Available</th></tr></thead>
        <tbody>
          @for (position of positions; track position.instrumentId) {
            <tr><td>{{instrumentLabel(position.instrumentId)}}</td><td class="right">{{position.quantity}}</td><td class="right">{{position.reservedQuantity}}</td><td class="right">{{position.quantity - position.reservedQuantity}}</td></tr>
          } @empty {
            <tr><td colspan="4" class="empty">No positions for this account</td></tr>
          }
        </tbody>
      </table>
    </section>
  `
})
export class PortfolioComponent {
  @Input() accounts: Account[] = [];
  @Input() instruments: Instrument[] = [];
  @Input() positions: Position[] = [];

  instrumentLabel(instrumentId: string) {
    return instrumentSymbol(this.instruments, instrumentId);
  }
}
