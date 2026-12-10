import { CurrencyPipe, DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { map } from 'rxjs';
import { Pedido, PedidosApiService } from './pedidos-api.service';

@Component({
  selector: 'app-pedidos',
  imports: [CurrencyPipe, DatePipe, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <a routerLink="/loja">← Voltar à loja</a>
      <h1>Meus pedidos</h1>
      @if (erro()) { <p role="alert">{{ erro() }}</p> }
      @if (carregando()) { <p role="status">Carregando pedidos…</p> }
      @else if (pedidos().length === 0) { <p>Você ainda não tem pedidos.</p> }
      @for (pedido of pedidos(); track pedido.id) {
        <article>
          <h2><a [routerLink]="['/meus-pedidos', pedido.id]">{{ pedido.marca }} {{ pedido.modelo }}</a></h2>
          <p>Pedido {{ pedido.id }} · {{ estado(pedido.estado) }}</p>
          <p>Preço reservado {{ pedido.preco | currency:'BRL':'symbol':'1.2-2':'pt-BR' }}</p>
          <p>Reserva até {{ pedido.expiraEm | date:'dd/MM/yyyy HH:mm' }}</p>
          @if (pedido.estado === 'AGUARDANDO_PAGAMENTO') {
            <a [routerLink]="['/meus-pedidos', pedido.id, 'pagamento']">Pagamento simulado</a>
            <button type="button" [disabled]="cancelando()" (click)="cancelar(pedido)">Cancelar pedido</button>
          }
          @if (pedido.formaPagamento) { <p>Forma simulada: {{ pedido.formaPagamento }}</p> }
        </article>
      }
    </main>
  `,
  styles: [`
    .page { max-width: 850px; margin: 2rem auto; padding: 0 1.25rem; }
    a { color: #a30028; } article { border: 1px solid #ddd; padding: 1.25rem; margin: 1rem 0; }
    button { background: #a30028; color: white; border: 0; padding: .75rem 1rem; cursor: pointer; }
    button:disabled { opacity: .6; } [role=alert] { color: #a30028; }
  `],
})
export class PedidosPage {
  private readonly api = inject(PedidosApiService);
  private readonly route = inject(ActivatedRoute);
  readonly pedidos = signal<Pedido[]>([]);
  readonly erro = signal('');
  readonly carregando = signal(true);
  readonly cancelando = signal(false);

  constructor() { this.carregar(); }

  carregar(): void {
    this.carregando.set(true);
    const id = this.route.snapshot.paramMap.get('id');
    const request = id ? this.api.buscar(Number(id)).pipe(map((pedido) => [pedido])) : this.api.listar();
    request.subscribe({
      next: (result) => { this.pedidos.set(result); this.carregando.set(false); },
      error: () => { this.erro.set('Não foi possível carregar os pedidos.'); this.carregando.set(false); },
    });
  }

  cancelar(pedido: Pedido): void {
    if (!globalThis.confirm('Cancelar esta reserva?')) return;
    this.cancelando.set(true);
    this.api.cancelar(pedido.id).subscribe({
      next: (atualizado) => {
        this.pedidos.update((lista) => lista.map((item) => item.id === atualizado.id ? atualizado : item));
        this.cancelando.set(false);
      },
      error: () => { this.erro.set('Não foi possível cancelar o pedido. Atualize a página e tente novamente.'); this.cancelando.set(false); },
    });
  }

  estado(valor: string): string {
    return ({ AGUARDANDO_PAGAMENTO: 'Aguardando pagamento', PAGO_SIMULADO: 'Pagamento simulado confirmado', CANCELADO: 'Cancelado', EXPIRADO: 'Reserva expirada' } as Record<string, string>)[valor] ?? valor;
  }
}
