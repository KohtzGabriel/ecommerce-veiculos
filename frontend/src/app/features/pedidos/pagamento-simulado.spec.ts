import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter, convertToParamMap } from '@angular/router';
import { PagamentoSimuladoPage } from './pagamento-simulado';

describe('PagamentoSimuladoPage', () => {
  it('envia somente a forma simulada e mostra a confirmação', () => {
    TestBed.configureTestingModule({ imports:[PagamentoSimuladoPage], providers:[provideHttpClient(), provideHttpClientTesting(), provideRouter([]),
      { provide:ActivatedRoute, useValue:{ snapshot:{ paramMap:convertToParamMap({ id:'5' }) } } }] });
    const fixture = TestBed.createComponent(PagamentoSimuladoPage);
    const http = TestBed.inject(HttpTestingController);
    const pedido = { id:5, estado:'AGUARDANDO_PAGAMENTO', preco:100, marca:'Marca', modelo:'Modelo', expiraEm:'2026-01-01T00:00:00Z' };
    http.expectOne('/api/pedidos/5').flush(pedido);
    fixture.componentInstance.forma.set('CARTAO');
    fixture.componentInstance.confirmar();
    const request = http.expectOne('/api/pedidos/5/pagamento-simulado');
    expect(request.request.body).toEqual({ forma:'CARTAO' });
    request.flush({ ...pedido, estado:'PAGO_SIMULADO' });
    expect(fixture.componentInstance.sucesso()).toContain('simulado aprovado');
    http.verify();
  });
});
