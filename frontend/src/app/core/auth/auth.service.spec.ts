import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AuthService } from './auth.service';

describe('AuthService', () => {
  let auth: AuthService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    sessionStorage.clear();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('recupera a sessão da API e descarta o token que a versão anterior persistia', () => {
    sessionStorage.setItem('tp2.auth.session', JSON.stringify({
      accessToken: 'jwt-antigo', expiresAt: '2099-01-01T00:00:00Z', roles: ['ADMINISTRADOR'],
    }));
    auth = TestBed.inject(AuthService);

    expect(auth.session()).toBeNull();
    auth.loadSession().subscribe();
    const request = http.expectOne('/auth/me');
    expect(request.request.method).toBe('GET');
    expect(request.request.headers.has('Authorization')).toBe(false);
    request.flush({ id: 21, email: 'cliente@example.com', nome: 'Cliente', roles: ['CLIENTE'] });

    expect(auth.session()?.id).toBe(21);
    expect(auth.hasRole('CLIENTE')).toBe(true);
    expect(auth.hasRole('ADMINISTRADOR')).toBe(false);
    expect(sessionStorage.getItem('tp2.auth.session')).toBeNull();
  });

  it('limpa a sessão em memória quando a API informa que a sessão expirou', () => {
    auth = TestBed.inject(AuthService);
    auth.loadSession().subscribe();
    http.expectOne('/auth/me').flush({ id: 1, email: 'admin@example.com', nome: 'Admin', roles: ['ADMINISTRADOR'] });

    auth.loadSession().subscribe((session) => expect(session).toBeNull());
    http.expectOne('/auth/me').flush(null, { status: 401, statusText: 'Unauthorized' });

    expect(auth.session()).toBeNull();
  });
});
