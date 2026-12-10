document.addEventListener('DOMContentLoaded', () => {
  const form = document.getElementById('kc-register-form');
  if (!form) return;

  const requiredFields = [
    'firstName', 'lastName', 'email', 'password', 'password-confirm',
    'cpf', 'dataNascimento', 'telefone', 'cep', 'logradouro', 'numero',
    'bairro', 'cidade', 'estado',
  ];

  for (const field of requiredFields) {
    const input = form.elements.namedItem(field);
    if (input instanceof HTMLInputElement) input.required = true;
  }
  form.noValidate = false;
});
