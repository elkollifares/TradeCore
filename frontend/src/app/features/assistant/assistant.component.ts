import {CommonModule} from '@angular/common';
import {HttpErrorResponse} from '@angular/common/http';
import {Component, inject} from '@angular/core';
import {FormControl, ReactiveFormsModule, Validators} from '@angular/forms';
import {MatProgressSpinnerModule} from '@angular/material/progress-spinner';
import {finalize, timeout, TimeoutError} from 'rxjs';
import {TradeCoreApi} from '../../core/tradecore-api.service';
import {AssistantReference} from '../../core/models';

interface ChatMessage {
  role: 'user' | 'assistant';
  content: string;
  references?: AssistantReference[];
}

@Component({
  selector: 'tc-assistant',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, MatProgressSpinnerModule],
  template: `
    <section class="assistant-shell" aria-label="TradeCore AI Assistant">
      <header class="assistant-header">
        <div><h2>TradeCore Assistant</h2>
          <p>Ask for grounded explanations based on your authorized trading data.</p></div>
        <button class="text-button" type="button" (click)="clear()" [disabled]="loading || messages.length === 0">Clear</button>
      </header>
      <div class="assistant-suggestions" aria-label="Suggested questions">
        @for (suggestion of suggestions; track suggestion) {
          <button type="button" (click)="ask(suggestion)" [disabled]="loading">{{suggestion}}</button>
        }
      </div>
      <div class="assistant-messages" aria-live="polite">
        @if (messages.length === 0) {
          <div class="assistant-empty"><strong>How can I help?</strong>
            <span>I can explain portfolios, orders, settlements and financial consistency. I cannot place or cancel orders.</span></div>
        }
        @for (chat of messages; track $index) {
          <article class="assistant-message" [class.user]="chat.role === 'user'">
            <span>{{chat.role === 'user' ? 'You' : 'Assistant'}}</span><p>{{chat.content}}</p>
            @if (chat.references?.length) {
              <div class="assistant-references">@for (reference of chat.references; track reference.source) {
                <small>{{reference.title || reference.source}}</small>
              }</div>
            }
          </article>
        }
        @if (loading) { <div class="assistant-thinking"><mat-spinner diameter="20"/><span>Checking live services and generating an answer…</span></div> }
      </div>
      @if (error) { <div class="notice error assistant-error">{{error}}</div> }
      <form class="assistant-form" (ngSubmit)="send()">
        <label for="assistant-message">Message</label>
        <textarea id="assistant-message" [formControl]="message" maxlength="2000" rows="3"
          placeholder="Why is my cash reserved?" (keydown.control.enter)="$event.preventDefault(); send()"></textarea>
        <div><small>{{message.value.length}} / 2000 · Ctrl+Enter to send</small>
          <button type="submit" [disabled]="loading || message.invalid">Send</button></div>
      </form>
    </section>
  `
})
export class AssistantComponent {
  private readonly api = inject(TradeCoreApi);
  readonly message = new FormControl('', {nonNullable: true, validators: [Validators.required, Validators.maxLength(2000)]});
  readonly suggestions = ['Explain my portfolio', 'Why is my cash reserved?', 'Analyze my rejected orders',
    "Summarize today's trades", 'Explain settlement', 'Check my account consistency'];
  messages: ChatMessage[] = [];
  loading = false;
  error = '';

  ask(suggestion: string) { this.message.setValue(suggestion); this.send(); }

  send() {
    const content = this.message.value.trim();
    if (!content || this.loading || this.message.invalid) return;
    this.messages = [...this.messages, {role: 'user', content}];
    this.error = '';
    this.loading = true;
    this.api.assistant(content).pipe(timeout({first: 100_000}), finalize(() => this.loading = false)).subscribe({
      next: response => {
        this.messages = [...this.messages, {role: 'assistant', content: response.answer, references: response.references}];
        if (this.message.value.trim() === content) this.message.reset('');
      },
      error: error => this.error = this.errorMessage(error)
    });
  }

  clear() { this.messages = []; this.error = ''; }

  private errorMessage(error: unknown) {
    if (error instanceof TimeoutError) return 'The local model did not respond in time. Please try a shorter question.';
    if (error instanceof HttpErrorResponse) {
      const body = error.error as {message?: string} | string | null;
      if (error.status === 429) return 'Too many requests. Please wait a minute before trying again.';
      if (error.status === 503) return 'The local AI model is unavailable. Check that Ollama and the configured model are running.';
      if (error.status === 502 || error.status === 504) {
        return 'The assistant gateway timed out. Your question has been kept so you can retry it.';
      }
      return typeof body === 'string' ? `Assistant request failed with HTTP ${error.status}.`
        : body?.message ?? `Assistant request failed with HTTP ${error.status}.`;
    }
    return 'The assistant is temporarily unavailable.';
  }
}
