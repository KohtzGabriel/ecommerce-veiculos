import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';

interface Endereco { cep:string; logradouro:string; numero:string; complemento:string | null; bairro:string; cidade:string; estado:string; }
interface Conta { nome:string; email:string; cpf:string; endereco:Endereco | null; }

@Component({ selector:'app-minha-conta', imports:[ReactiveFormsModule, RouterLink], templateUrl:'./minha-conta.html', styleUrl:'./minha-conta.scss', changeDetection:ChangeDetectionStrategy.OnPush })
export class MinhaContaPage {
  private readonly http = inject(HttpClient);
  private readonly fb = inject(NonNullableFormBuilder);
  readonly carregando = signal(true); readonly salvando = signal(false); readonly erro = signal(''); readonly sucesso = signal('');
  readonly email = signal(''); readonly cpf = signal('');
  readonly form = this.fb.group({ nome:['', [Validators.required, Validators.maxLength(120)]], endereco:this.fb.group({
    cep:['', [Validators.required, Validators.pattern('[0-9]{8}')]], logradouro:['', [Validators.required, Validators.maxLength(120)]],
    numero:['', [Validators.required, Validators.maxLength(20)]], complemento:['', Validators.maxLength(120)],
    bairro:['', [Validators.required, Validators.maxLength(80)]], cidade:['', [Validators.required, Validators.maxLength(80)]],
    estado:['', [Validators.required, Validators.pattern('[A-Z]{2}')]],
  }) });
  constructor() { this.carregar(); }
  carregar(): void {
    this.carregando.set(true); this.erro.set('');
    this.http.get<Conta>('/api/minha-conta').subscribe({ next: conta => {
      this.email.set(conta.email); this.cpf.set(conta.cpf);
      this.form.patchValue({ nome:conta.nome, endereco:conta.endereco ? { ...conta.endereco, complemento: conta.endereco.complemento ?? '' } : undefined });
      this.carregando.set(false);
    }, error: () => { this.erro.set('Não foi possível carregar seus dados.'); this.carregando.set(false); } });
  }
  salvar(): void {
    if (this.form.invalid) { this.form.markAllAsTouched(); this.erro.set('Revise os campos: CEP deve ter 8 dígitos e estado duas letras maiúsculas.'); return; }
    this.salvando.set(true); this.erro.set(''); this.sucesso.set('');
    this.http.put<Conta>('/api/minha-conta', this.form.getRawValue()).subscribe({
      next: () => { this.salvando.set(false); this.sucesso.set('Dados atualizados com sucesso.'); this.form.markAsPristine(); },
      error: () => { this.salvando.set(false); this.erro.set('Não foi possível salvar seus dados. Confira o formulário e tente novamente.'); },
    });
  }
}
