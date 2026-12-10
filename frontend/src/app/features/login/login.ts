import { NgOptimizedImage } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';

@Component({
  selector: 'app-login',
  imports: [NgOptimizedImage, RouterLink],
  templateUrl: './login.html',
  styleUrl: './login.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LoginPage {
  private readonly route = inject(ActivatedRoute);
  private readonly query = toSignal(this.route.queryParamMap, { requireSync: true });

  readonly isAdmin = this.route.snapshot.data['role'] === 'ADMINISTRADOR';
  readonly corrigirCadastro = computed(() => !this.isAdmin && this.query().get('erro') === 'cadastro-dados');
  readonly loginUrl = computed(() => {
    const params = new URLSearchParams({ area: this.isAdmin ? 'admin' : 'cliente' });
    const returnTo = this.query().get('returnTo');
    const returnPath = returnTo?.split(/[?#]/, 1)[0];
    if (returnTo && (this.isAdmin
      ? returnPath?.startsWith('/admin/') && returnPath !== '/admin/login'
      : returnPath === '/loja' || returnPath === '/minha-conta' || returnPath === '/meus-pedidos' || returnPath?.startsWith('/meus-pedidos/'))) {
      params.set('returnTo', returnTo);
    }
    return `/auth/login?${params}`;
  });
  readonly erro = computed(() => {
    switch (this.query().get('erro')) {
      case 'sem-perfil':
        return 'Esta conta não tem acesso a esta área.';
      case 'cadastro-dados':
        return 'Revise os dados desta conta para concluir o cadastro.';
      case 'cadastro':
        return 'Não foi possível concluir o cadastro. Se você já criou a conta, entre novamente para continuar.';
      case 'autenticacao':
        return 'Não foi possível entrar. Tente novamente.';
      default:
        return '';
    }
  });
}
