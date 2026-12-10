import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { AdminShell } from './admin-shell/admin-shell';

@Component({ template: '<p>Login administrativo</p>' })
class LoginDestination {}

describe('AdminShell', () => {
  it('apresenta a navegação de gestão e encerra a sessão ao sair', async () => {
    TestBed.configureTestingModule({
      imports: [AdminShell, LoginDestination],
      providers: [
        provideRouter([{ path: 'admin', component: AdminShell }, { path: 'admin/login', component: LoginDestination }]),
      ],
    });
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/admin', AdminShell);
    await harness.fixture.whenStable();

    const root = harness.routeNativeElement!;
    expect(root.textContent).toContain('Visão geral');
    expect(root.textContent).toContain('Pessoas');
    expect(root.textContent).toContain('Notas fiscais');
    const button = root.querySelector<HTMLButtonElement>('button[aria-label="Sair da área administrativa"]');
    expect(button?.form?.getAttribute('action')).toBe('/auth/logout?area=admin');
    expect(button?.form?.method).toBe('post');
  });
});
