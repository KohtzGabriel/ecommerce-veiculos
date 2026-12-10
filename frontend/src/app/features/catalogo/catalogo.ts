import { CurrencyPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { CatalogoApiService, VeiculoCatalogo } from './catalogo-api.service';
import { PedidosApiService } from '../pedidos/pedidos-api.service';

@Component({
  selector: 'app-catalogo',
  imports: [CurrencyPipe, RouterLink, ReactiveFormsModule],
  templateUrl: './catalogo.html',
  styleUrl: './catalogo.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CatalogoPage implements OnInit {
  private readonly api = inject(CatalogoApiService);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly pedidosApi = inject(PedidosApiService);
  private readonly router = inject(Router);

  readonly veiculos = signal<VeiculoCatalogo[]>([]);
  readonly carregando = signal(true);
  readonly falha = signal(false);
  readonly erroFiltro = signal('');
  readonly erroReserva = signal('');
  readonly reservando = signal(false);
  readonly filtros = this.fb.group({ modelo: [''], anoModelo: [''], marcaId: [''], precoMinimo: [''], precoMaximo: [''] });
  readonly logado = computed(() => this.auth.hasRole('CLIENTE'));
  readonly marcas = computed(() => [...new Map(this.veiculos().map((v) => [v.marcaId, v.marca])).entries()]
    .map(([id, nome]) => ({ id, nome })).sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR')));

  consultar(): void {
    const values = this.filtros.getRawValue();
    const minimo = values.precoMinimo == null || values.precoMinimo === '' ? null : Number(values.precoMinimo);
    const maximo = values.precoMaximo == null || values.precoMaximo === '' ? null : Number(values.precoMaximo);
    if ((minimo !== null && minimo < 0) || (maximo !== null && maximo < 0) || (minimo !== null && maximo !== null && minimo > maximo)) {
      this.erroFiltro.set('Informe uma faixa de preço válida: o mínimo não pode ser maior que o máximo.');
      return;
    }
    this.erroFiltro.set('');
    this.carregando.set(true); this.falha.set(false);
    this.api.listar({ modelo: values.modelo, anoModelo: values.anoModelo ? Number(values.anoModelo) : null, marcaId: values.marcaId ? Number(values.marcaId) : null, precoMinimo: minimo, precoMaximo: maximo }).subscribe({
      next: (veiculos) => { this.veiculos.set(veiculos); this.carregando.set(false); },
      error: () => { this.falha.set(true); this.carregando.set(false); },
    });
  }

  limparFiltros(): void { this.filtros.reset({ modelo: '', anoModelo: '', marcaId: '', precoMinimo: '', precoMaximo: '' }); this.consultar(); }

  reservar(id: number): void {
    if (!this.logado()) {
      void this.router.navigate(['/cliente/login'], { queryParams: { returnTo: '/loja' } });
      return;
    }
    this.erroReserva.set('');
    this.reservando.set(true);
    this.pedidosApi.reservar(id).subscribe({
      next: (pedido) => { this.reservando.set(false); void this.router.navigate(['/meus-pedidos', pedido.id]); },
      error: () => { this.reservando.set(false); this.erroReserva.set('Não foi possível reservar o veículo. Ele pode ter sido reservado por outro cliente.'); this.consultar(); },
    });
  }

  imagem(id: number): string {
    const photos = ['/assets/vehicles/coupe-illustrative.png', '/assets/vehicles/suv-illustrative.png', '/assets/vehicles/sedan-illustrative.png'];
    return photos[Math.abs(id) % photos.length];
  }

  ngOnInit(): void {
    this.auth.loadSession().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      error: () => undefined,
    });
    this.api.listar().subscribe({
      next: (veiculos) => { this.veiculos.set(veiculos); this.carregando.set(false); },
      error: () => { this.falha.set(true); this.carregando.set(false); },
    });
  }
}
