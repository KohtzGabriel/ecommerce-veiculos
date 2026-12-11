import { registerLocaleData } from '@angular/common';
import localePt from '@angular/common/locales/pt';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { PedidosPage } from './pedidos';
import { PedidosApiService } from './pedidos-api.service';

registerLocaleData(localePt, 'pt-BR');

describe('nota do pedido', () => {
  it('permite consultar a nota de saída no pedido', async () => {
    const api = { listar: () => of([{ id:7, marca:'Marca', modelo:'Carro', preco:100, estado:'PAGO_SIMULADO', expiraEm:'2026-12-11T12:00:00Z', notaId:3 }]),
      nota: () => of({ id:3, numero:'PED-7', serie:'PEDIDO', dataEmissao:'2026-12-11', valorTotal:100 }) };
    TestBed.configureTestingModule({ imports:[PedidosPage], providers:[provideRouter([]), {provide:PedidosApiService,useValue:api},
      {provide:ActivatedRoute,useValue:{snapshot:{paramMap:convertToParamMap({})}}}] });
    const fixture=TestBed.createComponent(PedidosPage); fixture.detectChanges();
    fixture.componentInstance.consultarNota(7); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('PED-7');
    expect(fixture.nativeElement.textContent).toContain('Nota interna de saída');
  });
});
