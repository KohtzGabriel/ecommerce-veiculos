import { CurrencyPipe, DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Pedido, PedidosApiService } from './pedidos-api.service';

@Component({ selector:'app-pagamento-simulado', imports:[CurrencyPipe, DatePipe, RouterLink],
  changeDetection:ChangeDetectionStrategy.OnPush, templateUrl:'./pagamento-simulado.html', styleUrl:'./pagamento-simulado.scss' })
export class PagamentoSimuladoPage {
  private readonly api = inject(PedidosApiService);
  private readonly route = inject(ActivatedRoute);
  readonly pedido = signal<Pedido | null>(null);
  readonly forma = signal('PIX');
  readonly carregando = signal(true);
  readonly enviando = signal(false);
  readonly erro = signal('');
  readonly sucesso = signal('');
  constructor() {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    if (!Number.isSafeInteger(id) || id <= 0) { this.erro.set('Pedido não encontrado.'); this.carregando.set(false); return; }
    this.api.buscar(id).subscribe({ next: pedido => { this.pedido.set(pedido); this.carregando.set(false); },
      error: () => { this.erro.set('Não foi possível carregar o pedido.'); this.carregando.set(false); } });
  }
  confirmar(): void {
    const pedido = this.pedido();
    if (!pedido || this.enviando()) return;
    this.enviando.set(true); this.erro.set(''); this.sucesso.set('');
    this.api.pagamentoSimulado(pedido.id, this.forma()).subscribe({
      next: atualizado => { this.pedido.set(atualizado); this.enviando.set(false); this.sucesso.set(atualizado.estado === 'PAGO_SIMULADO' ? 'Pagamento simulado aprovado.' : 'Forma simulada registrada. Aguarde a confirmação da equipe.'); },
      error: () => { this.enviando.set(false); this.erro.set('Não foi possível registrar a simulação. Verifique o prazo da reserva e tente novamente.'); },
    });
  }
}
