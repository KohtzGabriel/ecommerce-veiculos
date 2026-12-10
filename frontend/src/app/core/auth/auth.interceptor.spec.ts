import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from './auth.service';

describe('authInterceptor', () => {
  let http: HttpTestingController;
  let client: HttpClient;
  let auth: AuthService;
  const navigateByUrl = vi.fn(() => Promise.resolve(true));

  beforeEach(() => {
    navigateByUrl.mockClear();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: Router, useValue: { url: '/admin/home', createUrlTree: () => '/admin/login', navigateByUrl } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    client = TestBed.inject(HttpClient);
    auth = TestBed.inject(AuthService);
  });

  afterEach(() => http.verify());

  function loadAdminSession() {
    auth.loadSession().subscribe();
    http.expectOne('/auth/me').flush({
      id: 1, email: 'admin@example.com', nome: 'Admin', roles: ['ADMINISTRADOR'],
    });
  }

  it('envia chamadas protegidas sem um token no cabeçalho Authorization', () => {
    loadAdminSession();
    client.get('/api/admin/pessoas').subscribe();
    const request = http.expectOne('/api/admin/pessoas');
    expect(request.request.headers.has('Authorization')).toBe(false);
    request.flush([]);
  });

  it('retorna à entrada administrativa quando uma sessão ativa vence', () => {
    loadAdminSession();
    client.get('/api/admin/pessoas').subscribe({ error: () => undefined });
    http.expectOne('/api/admin/pessoas').flush(null, { status: 401, statusText: 'Unauthorized' });

    expect(auth.session()).toBeNull();
    expect(navigateByUrl).toHaveBeenCalledOnce();
  });
});
