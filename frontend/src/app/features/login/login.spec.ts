import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { LoginPage } from './login';

describe('LoginPage', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [LoginPage],
      providers: [
        provideRouter([
          { path: 'admin/login', component: LoginPage, data: { role: 'ADMINISTRADOR' } },
          { path: 'cliente/login', component: LoginPage, data: { role: 'CLIENTE' } },
        ]),
      ],
    });
  });

  it('encaminha a entrada administrativa ao backend e conserva o destino solicitado', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/admin/login?returnTo=%2Fadmin%2Fmarcas', LoginPage);
    const host = harness.routeNativeElement!;
    const login = host.querySelector<HTMLAnchorElement>('a[href^="/auth/login"]');

    expect(host.querySelector('input[type="password"]')).toBeNull();
    expect(new URL(login!.href).searchParams.get('area')).toBe('admin');
    expect(new URL(login!.href).searchParams.get('returnTo')).toBe('/admin/marcas');
    expect(host.querySelector('a[href="/auth/cadastro"]')).toBeNull();
  });

  it('oferece cadastro público e entrada de cliente sem coletar a senha', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/cliente/login', LoginPage);
    const host = harness.routeNativeElement!;
    const login = host.querySelector<HTMLAnchorElement>('a[href^="/auth/login"]');

    expect(host.textContent).toContain('Acesse sua conta de cliente');
    expect(login?.getAttribute('href')).toBe('/auth/login?area=cliente');
    expect(host.querySelector('input[type="password"]')).toBeNull();
    expect(host.querySelector('a[href="/auth/cadastro"]')?.textContent).toContain('Criar conta');
  });

  it('oferece correção no Keycloak quando os dados do cadastro precisam de revisão', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/cliente/login?erro=cadastro-dados', LoginPage);
    expect(harness.routeNativeElement?.querySelector('a[href="/auth/corrigir-cadastro"]')?.textContent)
      .toContain('Corrigir cadastro');

    await harness.navigateByUrl('/cliente/login?erro=cadastro', LoginPage);
    expect(harness.routeNativeElement?.querySelector('a[href="/auth/corrigir-cadastro"]')).toBeNull();
  });
});
