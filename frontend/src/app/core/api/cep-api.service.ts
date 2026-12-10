import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from './api-base-url';
import { CepResponse } from './api.models';

@Injectable({ providedIn: 'root' })
export class CepApiService {
  private readonly http = inject(HttpClient);

  buscar(cep: string): Observable<CepResponse> {
    const normalizedCep = cep.replace(/\D/g, '');
    return this.http.get<CepResponse>(`${API_BASE_URL}/ceps/${normalizedCep}`);
  }
}
