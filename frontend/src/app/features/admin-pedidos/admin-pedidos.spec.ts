import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AdminPedidosPage } from './admin-pedidos';
import { registerLocaleData } from '@angular/common';
import localePt from '@angular/common/locales/pt';

registerLocaleData(localePt, 'pt-BR');

describe('AdminPedidosPage', () => {
  it('consulta pedidos e permite filtrar por cliente', async () => {
    TestBed.configureTestingModule({ imports: [AdminPedidosPage], providers: [provideHttpClient(), provideHttpClientTesting()] });
    const fixture = TestBed.createComponent(AdminPedidosPage);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/admin/pedidos').flush([
      { id: 1, clienteNome: 'Ana Silva', marca: 'Marca', modelo: 'Sedan', preco: 100, criadoEm: '2026-01-01T00:00:00Z', expiraEm: '2026-01-04T00:00:00Z', estado: 'AGUARDANDO_PAGAMENTO' },
      { id: 2, clienteNome: 'Bruno', marca: 'Marca', modelo: 'SUV', preco: 200, criadoEm: '2026-01-01T00:00:00Z', expiraEm: '2026-01-04T00:00:00Z', estado: 'CANCELADO' },
    ]);
    fixture.componentInstance.busca.set('Ana');
    await fixture.whenStable(); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Ana Silva');
    expect(fixture.nativeElement.textContent).not.toContain('Bruno');
    http.verify();
  });
});
