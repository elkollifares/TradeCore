import {HttpErrorResponse} from '@angular/common/http';
import {ComponentFixture, TestBed} from '@angular/core/testing';
import {of, Subject} from 'rxjs';
import {AssistantResponse} from '../../core/models';
import {TradeCoreApi} from '../../core/tradecore-api.service';
import {AssistantComponent} from './assistant.component';

describe('AssistantComponent', () => {
  let fixture: ComponentFixture<AssistantComponent>;
  let component: AssistantComponent;
  let api: jasmine.SpyObj<TradeCoreApi>;

  beforeEach(async () => {
    api = jasmine.createSpyObj<TradeCoreApi>('TradeCoreApi', ['assistant']);
    await TestBed.configureTestingModule({
      imports: [AssistantComponent],
      providers: [{provide: TradeCoreApi, useValue: api}]
    }).compileComponents();
    fixture = TestBed.createComponent(AssistantComponent);
    component = fixture.componentInstance;
  });

  it('keeps the conversation and input when the gateway times out', () => {
    const pending = new Subject<AssistantResponse>();
    api.assistant.and.returnValue(pending);
    component.messages = [{role: 'assistant', content: 'Previous answer'}];
    component.message.setValue('Custom portfolio question');

    component.send();

    expect(component.message.value).toBe('Custom portfolio question');
    expect(component.messages.map(message => message.content))
      .toEqual(['Previous answer', 'Custom portfolio question']);

    pending.error(new HttpErrorResponse({status: 504, error: '<html>Gateway Time-out</html>'}));

    expect(component.message.value).toBe('Custom portfolio question');
    expect(component.messages.map(message => message.content))
      .toEqual(['Previous answer', 'Custom portfolio question']);
    expect(component.error).toContain('gateway timed out');
    expect(component.error).not.toContain('<html>');
  });

  it('clears the submitted input only after a successful answer', () => {
    api.assistant.and.returnValue(of({
      answer: 'Grounded answer', references: [], requestId: 'request-1',
      generatedAt: '2026-11-29T00:00:00Z'
    }));
    component.message.setValue('Custom portfolio question');

    component.send();

    expect(component.message.value).toBe('');
    expect(component.messages.map(message => message.content))
      .toEqual(['Custom portfolio question', 'Grounded answer']);
    expect(component.loading).toBeFalse();
  });
});
