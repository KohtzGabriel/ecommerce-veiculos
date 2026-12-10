export type AuthRole = 'ADMINISTRADOR' | 'CLIENTE';

export interface AuthSession {
  id: number;
  email: string;
  nome: string;
  roles: AuthRole[];
}
