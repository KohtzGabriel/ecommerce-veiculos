import { CurrencyPipe, DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

interface PedidoAdministrativo {
  id: number; clienteNome: string; veiculoId: number; marca: string; modelo: string;
  preco: number; criadoEm: string; expiraEm: string; estado: string; encerradoEm: string | null;
  formaPagamento?: string | null;
  notaPendente?: boolean; notaId?: number | null;
}

@Component({
  selector: 'app-admin-pedidos', imports: [CurrencyPipe, DatePipe, RouterLink],
  templateUrl: './admin-pedidos.html', styleUrl: './admin-pedidos.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminPedidosPage {
  private readonly http = inject(HttpClient);
  readonly pedidos = signal<PedidoAdministrativo[]>([]);
  readonly busca = signal('');
  readonly filtroEstado = signal('');
  readonly carregando = signal(true);
  readonly erro = signal(false);
  readonly confirmando = signal<number | null>(null);
  readonly mensagem = signal('');
  readonly filtrados = computed(() => {
    const busca = this.busca().trim().toLocaleLowerCase('pt-BR');
    return this.pedidos().filter(p => (!this.filtroEstado() || p.estado === this.filtroEstado()) &&
      (!busca || `${p.id} ${p.clienteNome} ${p.marca} ${p.modelo}`.toLocaleLowerCase('pt-BR').includes(busca)));
  });
  constructor() { this.carregar(); }
  carregar(): void {
    this.carregando.set(true); this.erro.set(false);
    this.http.get<PedidoAdministrativo[]>('/api/admin/pedidos').subscribe({
      next: pedidos => { this.pedidos.set(pedidos); this.carregando.set(false); },
      error: () => { this.erro.set(true); this.carregando.set(false); },
    });
  }
  estado(estado: string): string {
    return ({ AGUARDANDO_PAGAMENTO: 'Aguardando pagamento', PAGO_SIMULADO: 'Pagamento simulado confirmado', CANCELADO: 'Cancelado', EXPIRADO: 'Expirado' } as Record<string, string>)[estado] ?? estado;
  }
  confirmar(pedido: PedidoAdministrativo): void {
    if (!globalThis.confirm('Confirmar este pagamento simulado? Nenhum pagamento real será processado.')) return;
    this.confirmando.set(pedido.id); this.mensagem.set('');
    this.http.post(`/api/admin/pedidos/${pedido.id}/confirmar-pagamento-simulado`, {}).subscribe({
      next: () => { this.confirmando.set(null); this.mensagem.set('Pagamento simulado confirmado.'); this.carregar(); },
      error: () => { this.confirmando.set(null); this.mensagem.set('Não foi possível confirmar. Verifique o prazo e a situação do pedido.'); this.carregar(); },
    });
  }
  tentarNota(pedido: PedidoAdministrativo): void {
    this.confirmando.set(pedido.id); this.mensagem.set('');
    this.http.post(`/api/admin/pedidos/${pedido.id}/tentar-nota`, {}).subscribe({
      next: () => { this.confirmando.set(null); this.mensagem.set('Nota interna criada.'); this.carregar(); },
      error: () => { this.confirmando.set(null); this.mensagem.set('A nota continua pendente. Verifique os dados e tente novamente.'); this.carregar(); },
    });
  }
}
