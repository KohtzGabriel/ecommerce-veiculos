import { CurrencyPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { PedidosApiService } from '../pedidos/pedidos-api.service';
import { CatalogoApiService, VeiculoCatalogo } from './catalogo-api.service';

@Component({
  selector: 'app-veiculo-detalhe',
  imports: [CurrencyPipe, RouterLink],
  templateUrl: './veiculo-detalhe.html',
  styleUrl: './veiculo-detalhe.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class VeiculoDetalhePage implements OnInit {
  private readonly api = inject(CatalogoApiService);
  private readonly auth = inject(AuthService);
  private readonly pedidos = inject(PedidosApiService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  readonly veiculo = signal<VeiculoCatalogo | null>(null);
  readonly carregando = signal(true);
  readonly erro = signal('');
  readonly reservando = signal(false);
  readonly sessaoCarregando = signal(true);

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    if (!Number.isSafeInteger(id) || id <= 0) { this.carregando.set(false); this.erro.set('Veículo não encontrado.'); return; }
    this.auth.loadSession().subscribe({ next: () => this.sessaoCarregando.set(false), error: () => this.sessaoCarregando.set(false) });
    this.api.detalhar(id).subscribe({
      next: (veiculo) => { this.veiculo.set(veiculo); this.carregando.set(false); },
      error: () => { this.erro.set('Veículo indisponível ou não encontrado.'); this.carregando.set(false); },
    });
  }

  reservar(): void {
    const veiculo = this.veiculo();
    if (!veiculo || this.reservando()) return;
    if (!this.auth.hasRole('CLIENTE')) {
      void this.router.navigate(['/cliente/login'], { queryParams: { returnTo: '/loja' } });
      return;
    }
    this.erro.set(''); this.reservando.set(true);
    this.pedidos.reservar(veiculo.id).subscribe({
      next: (pedido) => { this.reservando.set(false); void this.router.navigate(['/meus-pedidos', pedido.id]); },
      error: () => { this.reservando.set(false); this.erro.set('Não foi possível reservar. O veículo pode não estar mais disponível.'); },
    });
  }

  imagem(id: number): string {
    return ['/assets/vehicles/coupe-illustrative.png', '/assets/vehicles/suv-illustrative.png', '/assets/vehicles/sedan-illustrative.png'][Math.abs(id) % 3];
  }
}
