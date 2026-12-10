import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { of } from 'rxjs';
import { roleGuard } from './auth.guards';
import { AuthSession } from './auth.models';
import { AuthService } from './auth.service';

@Component({ template: '<h1>restricted</h1>' })
class RestrictedPage {}

@Component({ template: '<h1>login</h1>' })
class LoginPage {}

@Component({ template: '<h1>catalog</h1>' })
class CatalogPage {}

describe('roleGuard', () => {
  async function openAdminRoute(session: AuthSession | null) {
    TestBed.configureTestingModule({
      imports: [RestrictedPage, LoginPage, CatalogPage],
      providers: [
        provideRouter([
          { path: 'admin/home', component: RestrictedPage, canActivate: [roleGuard], data: { role: 'ADMINISTRADOR' } },
          { path: 'admin/login', component: LoginPage },
          { path: 'cliente/login', component: LoginPage },
          { path: 'loja', component: CatalogPage },
        ]),
        { provide: AuthService, useValue: { loadSession: () => of(session) } },
      ],
    });
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/admin/home');
    return TestBed.inject(Router);
  }

  it('redireciona para login com destino de retorno quando não há sessão', async () => {
    const router = await openAdminRoute(null);
    expect(router.parseUrl(router.url).queryParams['returnTo']).toBe('/admin/home');
    expect(router.url.split('?')[0]).toBe('/admin/login');
  });

  it('redireciona cliente para o mostruário ao acessar gestão', async () => {
    const router = await openAdminRoute({
      id: 2, email: 'cliente@example.com', nome: 'Cliente', roles: ['CLIENTE'],
    });
    expect(router.url).toBe('/loja');
  });

  it('permite acesso ao administrador autenticado', async () => {
    const router = await openAdminRoute({
      id: 1, email: 'admin@example.com', nome: 'Admin', roles: ['ADMINISTRADOR'],
    });
    expect(router.url).toBe('/admin/home');
  });
});
