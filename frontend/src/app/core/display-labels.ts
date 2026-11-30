import {AccountReference, Instrument} from './models';

export function accountReference(accounts: AccountReference[], accountId: string): string {
  return accounts.find(account => account.id === accountId)?.accountNumber ?? 'Unknown account';
}

export function instrumentSymbol(instruments: Instrument[], instrumentId: string): string {
  return instruments.find(instrument => instrument.id === instrumentId)?.symbol ?? 'Unknown instrument';
}
