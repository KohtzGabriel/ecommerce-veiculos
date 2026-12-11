import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { API_BASE_URL } from '../../core/api/api-base-url';

export interface Pedido {
  id: number;
  veiculoId: number;
  modelo: string;
  marca: string;
  preco: number;
  criadoEm: string;
  expiraEm: string;
  estado: string;
  encerradoEm: string | null;
  formaPagamento?: string | null;
  notaPendente?: boolean;
  notaId?: number | null;
}
export interface NotaPedido { id:number; numero:string; serie:string; dataEmissao:string; valorTotal:number; }

@Injectable({ providedIn: 'root' })
export class PedidosApiService {
  private readonly http = inject(HttpClient);
  reservar(veiculoId: number) {
    return this.http.post<Pedido>(`${API_BASE_URL}/pedidos`, { veiculoId });
  }
  listar() { return this.http.get<Pedido[]>(`${API_BASE_URL}/pedidos`); }
  buscar(id: number) { return this.http.get<Pedido>(`${API_BASE_URL}/pedidos/${id}`); }
  cancelar(id: number) { return this.http.post<Pedido>(`${API_BASE_URL}/pedidos/${id}/cancelar`, {}); }
  pagamentoSimulado(id: number, forma: string) { return this.http.post<Pedido>(`${API_BASE_URL}/pedidos/${id}/pagamento-simulado`, { forma }); }
  nota(id: number) { return this.http.get<NotaPedido>(`${API_BASE_URL}/pedidos/${id}/nota`); }
}
