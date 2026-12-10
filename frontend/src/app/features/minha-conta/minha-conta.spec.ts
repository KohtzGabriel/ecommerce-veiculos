import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { MinhaContaPage } from './minha-conta';

describe('MinhaContaPage', () => {
  it('carrega e salva os dados do próprio cliente', () => {
    TestBed.configureTestingModule({ imports:[MinhaContaPage], providers:[provideHttpClient(), provideHttpClientTesting(), provideRouter([])] });
    const fixture = TestBed.createComponent(MinhaContaPage);
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/minha-conta').flush({ nome:'Ana', email:'ana@example.test', cpf:'12345678900', endereco:null });
    fixture.componentInstance.form.patchValue({ nome:'Ana Souza', endereco:{ cep:'77000000', logradouro:'Rua Um', numero:'1', complemento:'', bairro:'Centro', cidade:'Palmas', estado:'TO' } });
    fixture.componentInstance.salvar();
    const request = http.expectOne('/api/minha-conta');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body.nome).toBe('Ana Souza');
    expect(request.request.body.email).toBeUndefined();
    request.flush({});
    expect(fixture.componentInstance.sucesso()).toContain('atualizados');
    http.verify();
  });
});
