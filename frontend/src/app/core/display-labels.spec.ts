import {accountReference, instrumentSymbol} from './display-labels';

describe('display labels', () => {
  const accounts = [{
    id: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
    accountNumber: 'DEMO-BUY-001',
    availableCash: 998000,
    reservedCash: 0
  }];
  const instruments = [{
    id: '11111111-1111-1111-1111-111111111111',
    symbol: 'ACME'
  }];

  it('resolves real account references and instrument symbols without exposing UUIDs', () => {
    expect(accountReference(accounts, accounts[0].id)).toBe('DEMO-BUY-001');
    expect(instrumentSymbol(instruments, instruments[0].id)).toBe('ACME');
  });

  it('uses readable fallbacks for identifiers absent from reference data', () => {
    expect(accountReference(accounts, 'missing')).toBe('Unknown account');
    expect(instrumentSymbol(instruments, 'missing')).toBe('Unknown instrument');
  });
});
