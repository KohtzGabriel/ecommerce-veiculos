import { ChangeDetectionStrategy, Component, signal } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

@Component({
  selector: 'app-admin-shell',
  imports: [RouterLink, RouterLinkActive, RouterOutlet],
  templateUrl: './admin-shell.html',
  styleUrl: './admin-shell.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminShell {
  readonly menuAberto = signal(false);
  readonly links = [
    { label: 'Visão geral', path: '/admin/home', icon: '⌂' },
    { label: 'Pedidos', path: '/admin/pedidos', icon: '▤' },
    { label: 'Pessoas', path: '/admin/pessoas', icon: '♙' },
    { label: 'Clientes', path: '/admin/clientes', icon: '◎' },
    { label: 'Usuários', path: '/admin/usuarios', icon: '♧' },
    { label: 'Fornecedores', path: '/admin/fornecedores', icon: '▱' },
    { label: 'Marcas', path: '/admin/marcas', icon: '◇' },
    { label: 'Veículos', path: '/admin/veiculos', icon: '▰' },
    { label: 'Notas fiscais', path: '/admin/notas-fiscais', icon: '▤' },
    { label: 'Endereços', path: '/admin/enderecos', icon: '⌖' },
  ];
}
