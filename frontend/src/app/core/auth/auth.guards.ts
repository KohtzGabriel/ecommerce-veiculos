import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import { AuthRole } from './auth.models';
import { AuthService } from './auth.service';

export const roleGuard: CanActivateFn = (route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const role = route.data['role'] as AuthRole;
  const loginPath = role === 'ADMINISTRADOR' ? '/admin/login' : '/cliente/login';
  const returnTo = state.url;

  return auth.loadSession().pipe(
    map((session) => {
      if (!session) return router.createUrlTree([loginPath], { queryParams: { returnTo } });
      if (session.roles.includes(role)) return true;
      return router.parseUrl(session.roles.includes('ADMINISTRADOR') ? '/admin/home' : '/loja');
    }),
    catchError(() => of(router.createUrlTree([loginPath], {
      queryParams: { returnTo, erro: 'autenticacao' },
    }))),
  );
};
