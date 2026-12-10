import { isPlatformBrowser } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, PLATFORM_ID, inject, signal } from '@angular/core';
import { Observable, catchError, of, tap, throwError } from 'rxjs';
import { AuthApiService } from './auth-api.service';
import { AuthRole, AuthSession } from './auth.models';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly api = inject(AuthApiService);
  private readonly currentSession = signal<AuthSession | null>(null);
  readonly session = this.currentSession.asReadonly();

  constructor() {
    if (isPlatformBrowser(inject(PLATFORM_ID))) {
      try {
        globalThis.sessionStorage.removeItem('tp2.auth.session');
      } catch {
        // Legacy token removal is optional when browser storage is unavailable.
      }
    }
  }

  loadSession(): Observable<AuthSession | null> {
    return this.api.session().pipe(
      tap((session) => this.currentSession.set(session)),
      catchError((error: unknown) => {
        this.clearSession();
        return error instanceof HttpErrorResponse && error.status === 401
          ? of(null)
          : throwError(() => error);
      }),
    );
  }

  hasRole(role: AuthRole): boolean {
    return this.session()?.roles.includes(role) === true;
  }

  clearSession(): void {
    this.currentSession.set(null);
  }
}
