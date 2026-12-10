import { ErrorHandler, Injectable, signal } from '@angular/core';

@Injectable({ providedIn: 'root' })
export class AppErrorHandler implements ErrorHandler {
  private readonly failed = signal(false);
  readonly hasUnexpectedError = this.failed.asReadonly();

  handleError(): void {
    this.failed.set(true);
    console.error('VetManager detectó un error inesperado.');
  }
}
