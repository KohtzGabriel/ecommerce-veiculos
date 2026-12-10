# Imagens de Produtos com AWS S3 — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Permitir que a equipe administrativa envie, visualize e remova imagens de veículos no bucket privado AWS S3, e que o catálogo público exiba essas imagens.

**Architecture:** A API Quarkus usa AWS SDK for Java 2.x por meio da extensão S3 compatível com a versão atual do Quarkus. Os bytes ficam no bucket privado da AWS na região `us-east-2`; o PostgreSQL guarda somente metadados e a chave aleatória do objeto. A API controla upload e exclusão com JWT de administrador e serve as imagens públicas do catálogo, sem expor credenciais ou tornar o bucket público. No Angular, a gestão de imagens fica junto aos detalhes administrativos do veículo e o catálogo troca as ilustrações locais pelas fotos cadastradas, mantendo um fallback.

**Tech Stack:** Java 25, Quarkus 3.38.3, AWS SDK for Java 2.x / Quarkus Amazon S3 extension, PostgreSQL, Angular 21, AWS S3 (`us-east-2`).

**Spec:** Requisitos da atividade enviados pelo usuário: upload via Angular e Quarkus; Object Storage S3; visualização/download e exclusão; imagens de produtos no catálogo; validação de tipo e tamanho.

## Abordagem escolhida

Usar o bucket AWS já criado pelo usuário, com acesso feito somente pelo backend. A aplicação usa o cliente S3 oficial da AWS e a cadeia de credenciais temporárias/perfil local; o navegador nunca recebe chave secreta. O bucket permanece privado e os dados do banco apontam para objetos por uma chave gerada pela aplicação. A documentação AWS recomenda credenciais temporárias para desenvolvimento local e permissões IAM delimitadas aos recursos necessários; o cliente Quarkus aceita região e endpoint S3 configuráveis. Fontes: [credenciais no AWS SDK for Java 2.x](https://docs.aws.amazon.com/sdk-for-java/latest/developer-guide/credentials-chain.html), [AWS CLI login para desenvolvimento local](https://docs.aws.amazon.com/cli/latest/userguide/cli-configure-sign-in.html), [ações e recursos IAM para S3](https://docs.aws.amazon.com/AmazonS3/latest/userguide/using-with-s3-policy-actions.html), [cliente Amazon S3 para Quarkus](https://docs.quarkiverse.io/quarkus-amazon-services/3.23.x/amazon-s3.html).

O escopo inicial cobre imagens de veículos (os produtos exibidos atualmente no catálogo), com uma estrutura `ImagemProduto` ligada à entidade abstrata `Produto` para permitir expansão posterior sem expor upload genérico agora. Limite padrão proposto: 5 MiB por imagem; aceitar JPEG, PNG e WebP; rejeitar SVG e validar assinatura do conteúdo no backend, além do MIME informado pelo navegador.

## Global Constraints

- Região AWS do bucket: `us-east-2`.
- Não incluir access keys, secret keys, tokens, nome de conta nem credenciais no repositório, no Angular ou na URL do catálogo.
- O bucket deve continuar privado; não habilitar ACL pública nem política pública para leitura.
- Armazenar os bytes no S3 e apenas metadados/chave do objeto no PostgreSQL.
- Aplicar autorização de administrador no backend para upload e exclusão; validação de rota Angular não substitui autorização da API.
- Expor no catálogo somente imagens associadas a veículos retornados como disponíveis.
- Aceitar apenas JPEG, PNG e WebP com tamanho máximo de 5 MiB por arquivo; validar assinatura do conteúdo recebido, não confiar somente no `Content-Type`.
- Preservar as convenções do projeto: DTO → Resource → Service → Repository; Angular standalone, signals, `OnPush`, Reactive Forms, serviço HTTP dedicado e testes Vitest.
- O backend usa Hibernate `validate` e mantém Flyway automático desabilitado; a alteração de schema deve vir em migration/documentação explícita e não ser aplicada silenciosamente em banco de produção.
- Testes normais não devem precisar de conta AWS, bucket real ou gerar cobranças; cobrir integração por uma abstração de storage substituível por fake/mock. Fazer uma verificação manual opt-in no bucket real.

## Review Focus

- Arquivo acima de 5 MiB ou MIME permitido com bytes incompatíveis precisa ser rejeitado antes de persistir metadata ou objeto; cobrir no teste de resource/service.
- Falha do S3 durante upload não pode deixar registro de imagem utilizável no PostgreSQL; cobrir na integração do serviço.
- Falha de persistência após upload S3 precisa acionar compensação para remover o objeto; se a compensação também falhar, registrar a chave no log com contexto suficiente para limpeza manual, sem revelar credenciais.
- Falha/timeout do S3 na exclusão não pode apagar os metadados; manter a imagem listada para que a operação possa ser tentada novamente.
- Chave inexistente no S3 para metadado existente deve resultar em resposta controlada (404), não erro 500; cobrir no recurso público.

---

## Arquivos e responsabilidades

- `backend/pom.xml`: dependência S3 AWS SDK v2 integrada à versão Quarkus existente.
- `backend/src/main/resources/application.properties`: bucket e região configuráveis; uso do perfil/credenciais providos pelo ambiente, sem segredos versionados.
- `backend/src/main/resources/db/migration/V3__produto_imagens.sql`: tabela de metadados de imagens e FK para `Produto`.
- `backend/src/main/java/br/unitins/tp2/model/ImagemProduto.java`: entidade JPA de metadata, chave S3, nome original seguro, MIME, tamanho, ordem e indicador de capa.
- `backend/src/main/java/br/unitins/tp2/dto/ImagemProdutoResponse.java`: retorno sem credenciais ou segredo e com rotas de conteúdo e download da API.
- `backend/src/main/java/br/unitins/tp2/dto/ImagemProdutoUpload.java`: binding multipart; não usar DTO JSON para receber bytes.
- `backend/src/main/java/br/unitins/tp2/mapper/ImagemProdutoMapper.java`: conversão de metadata para response.
- `backend/src/main/java/br/unitins/tp2/repository/ImagemProdutoRepository.java`: consultas por produto e por id associado ao produto.
- `backend/src/main/java/br/unitins/tp2/service/ArmazenamentoObjeto.java`: interface pequena para put/get/delete de objetos, desacoplada do AWS SDK.
- `backend/src/main/java/br/unitins/tp2/service/S3ArmazenamentoObjeto.java`: implementação S3 que gera `S3Client` pelo CDI e usa o bucket/região configurados.
- `backend/src/main/java/br/unitins/tp2/service/ImagemProdutoService.java` e `ImagemProdutoServiceImpl.java`: validação de assinatura/tamanho, vínculo a produto, regra de capa e compensação de falha.
- `backend/src/main/java/br/unitins/tp2/resource/ImagemProdutoAdministrativoResource.java`: listagem, multipart upload e DELETE sob `/admin/veiculos`, protegidos por `ADMINISTRADOR`.
- `backend/src/main/java/br/unitins/tp2/resource/ImagemCatalogoResource.java`: GET público do conteúdo de imagem, verificando associação com veículo do catálogo.
- `backend/src/main/java/br/unitins/tp2/dto/CatalogoVeiculoResponse.java`, `backend/src/main/java/br/unitins/tp2/resource/CatalogoResource.java`: fornecer URLs da API para imagens do produto sem URL pública do bucket.
- `backend/src/main/java/br/unitins/tp2/service/NotaFiscalServiceImpl.java`: garantir limpeza dos objetos e metadata quando excluir uma NF de entrada que remova um veículo, respeitando primeiro falhas de storage.
- Testes backend em `backend/src/test/java/br/unitins/tp2/service/ImagemProdutoServiceTest.java`, `backend/src/test/java/br/unitins/tp2/resource/ImagemProdutoAdministrativoResourceTest.java`, `backend/src/test/java/br/unitins/tp2/resource/ImagemCatalogoResourceTest.java` e `backend/src/test/java/br/unitins/tp2/resource/NotaFiscalVeiculoIntegrationTest.java`.
- `frontend/src/app/core/api/api.models.ts`: contratos tipados para imagens e campos de imagem no catálogo.
- `frontend/src/app/features/admin-workspace/veiculo-imagens-api.service.ts`: chamadas multipart e operações de imagens do veículo.
- `frontend/src/app/features/admin-workspace/veiculo-imagens/veiculo-imagens.ts`, `.html`, `.scss` e `.spec.ts`: componente focado para envio, pré-visualização, capa e exclusão.
- `frontend/src/app/features/admin-workspace/admin-workspace.ts` e `.html`: integrar o componente na visualização/detalhes administrativos do veículo.
- `frontend/src/app/features/catalogo/catalogo-api.service.ts`, `frontend/src/app/features/catalogo/catalogo.ts`, `.html`, `.scss` e `.spec.ts`: carregar e exibir as fotos do catálogo, mantendo ilustração local quando não houver foto.
- `docs/api/imagens-produto.md`, `README.md` e `.env.example` (ou documentação equivalente): descrever pré-requisitos IAM, variáveis de configuração, uso e verificação, sem credenciais reais.

## Endpoints

- `GET /admin/veiculos/{veiculoId}/imagens`: lista metadata, restrito a administrador.
- `POST /admin/veiculos/{veiculoId}/imagens`: recebe uma imagem por `multipart/form-data`, restrito a administrador; cria chave opaca, envia ao S3 e persiste metadata.
- `DELETE /admin/veiculos/{veiculoId}/imagens/{imagemId}`: remove objeto S3 e metadata; se a remoção no S3 falhar, mantém metadata e retorna erro controlado.
- `GET /admin/veiculos/{veiculoId}/imagens/{imagemId}/download`: baixa o arquivo como `Content-Disposition: attachment`, restrito a administrador.
- `GET /catalogo/veiculos/{veiculoId}/imagens/{imagemId}/conteudo`: retorna bytes e `Content-Type` permitido somente se a imagem pertence a veículo disponível; inclui `X-Content-Type-Options: nosniff` e cache curto.
- `GET /catalogo/veiculos`: inclui lista ordenada de URLs da API para imagens; sem imagens, Angular usa fallback estático existente.

## Task 1: AWS S3 client e configuração segura

**Files:** `backend/pom.xml`, `backend/src/main/resources/application.properties`, `.env.example`, `README.md`.

**Interfaces:** Produces `ArmazenamentoObjeto` com operações `put(String key, byte[] bytes, String contentType)`, `get(String key) -> StoredObject(bytes, contentType)`, e `delete(String key)`; aceita valores configuráveis `S3_BUCKET` e `AWS_REGION` (default `us-east-2`).

- [ ] **Step 1: Escrever teste de configuração/client factory** que prove que o bean S3 usa `AWS_REGION=us-east-2`, bucket externo e credencial do provider chain, e que endpoint/custom endpoint não é obrigatório para AWS.
- [ ] **Step 2: Executar teste e confirmar falha inicial** por falta do bean/configuração.
- [ ] **Step 3: Adicionar dependência Quarkus Amazon S3 compatível com Quarkus 3.38.3**, validando o BOM/versão estável no Maven Central; não copiar versão Beta nem fixar SDK transitivo sem necessidade.
- [ ] **Step 4: Configurar `S3_BUCKET` obrigatório e região `us-east-2`**, desabilitar S3 DevServices para o perfil que acessa AWS real e manter credenciais na cadeia padrão/profile AWS local, não em properties.
- [ ] **Step 5: Implementar `ArmazenamentoObjeto` e o adapter `S3ArmazenamentoObjeto`** com operações put/get/delete usando AWS SDK v2; nenhum endpoint público do bucket no código.
- [ ] **Step 6: Rodar teste unitário do adapter com `S3Client` mockado** e confirmar operações, chaves e propagação de falha sem chamada AWS real.

## Task 2: Modelo, migration e regras de imagem

**Files:** criar `model/ImagemProduto.java`, DTOs, mapper, repository, `service/ImagemProdutoService.java`, `service/ImagemProdutoServiceImpl.java`, migration `V3__produto_imagens.sql`; atualizar serviço de NF para remoção relacionada; adicionar testes de serviço.

**Interfaces:** Consumes `ArmazenamentoObjeto` da Task 1. Produces `ImagemProdutoResponse(id, nomeOriginal, contentType, tamanhoBytes, principal, urlConteudo, urlDownload)` e métodos de serviço `listar(Long veiculoId)`, `adicionar(Long veiculoId, Upload)`, `buscarConteudo(Long veiculoId, Long imagemId)` e `excluir(Long veiculoId, Long imagemId)`.

- [ ] **Step 1: Escrever testes de serviço** para arquivo válido JPEG/PNG/WebP até 5 MiB, excesso de tamanho, bytes que não correspondem ao MIME, extensão/SVG recusados, veículo inexistente e regra de imagem principal.
- [ ] **Step 2: Executar testes e confirmar falhas** antes de criar entidade e serviço.
- [ ] **Step 3: Criar `ImagemProduto` com FK obrigatória para `Produto`**, chave de objeto UUID sem nome controlado pelo usuário, MIME da whitelist, tamanho, nome original apenas como metadata sanitizada, ordem e flag de principal; adicionar repository com consultas que validem vínculo do produto.
- [ ] **Step 4: Criar migration PostgreSQL `V3__produto_imagens.sql`** com FK, índices por `produto_id`, `object_key` única e constraints para tamanho/MIME quando apropriado; registrar no guia a aplicação explícita da migration conforme o projeto atual mantém Flyway automático desligado.
- [ ] **Step 5: Implementar validação de conteúdo e serviço** sem confiar no MIME/extensão do browser; gerar chave `produtos/{produtoId}/{uuid}`; no upload, remover do S3 se persistência de metadata falhar; no delete, apagar objeto antes da linha e manter metadata se S3 falhar.
- [ ] **Step 6: Integrar exclusão de veículo por remoção de NF de entrada** para limpar os objetos e metadata associados antes de excluir o produto; qualquer falha de storage deve interromper a exclusão fiscal, preservando NF e veículo.
- [ ] **Step 7: Rodar os testes da Task 2** e confirmar os cenários de validação, rollback/compensação, chave única e remoção vinculada.

## Task 3: API administrativa e leitura do catálogo

**Files:** criar `resource/ImagemProdutoAdministrativoResource.java`, `resource/ImagemCatalogoResource.java`, testes de resource; atualizar `CatalogoVeiculoResponse.java` e `CatalogoResource.java`.

**Interfaces:** Consumes o serviço da Task 2. Produces os cinco endpoints descritos acima. Upload usa Quarkus REST multipart `multipart/form-data`; preview responde com MIME validado e disposition `inline`, download responde com disposition `attachment` e nome seguro.

- [ ] **Step 1: Escrever testes REST** para acesso não autenticado/cliente receber 401/403 em rotas administrativas, administrador conseguir listar/upload/delete, catálogo carregar URLs e leitura de conteúdo funcionar para veículo disponível.
- [ ] **Step 2: Escrever testes de falha** para ID de imagem pertencente a outro veículo, veículo não disponível no endpoint público, imagem inexistente no S3 (404), exceção do S3 (erro controlado sem stack trace exposta), preview inline e download com `Content-Disposition: attachment`.
- [ ] **Step 3: Executar os testes REST e confirmar falhas iniciais** por ausência dos recursos/rotas.
- [ ] **Step 4: Implementar os resources** como camada HTTP fina, aplicar `@RolesAllowed("ADMINISTRADOR")` nas operações administrativas, validar IDs e limitar o resultado público ao escopo do catálogo.
- [ ] **Step 5: Estender resposta do catálogo com imagens ordenadas** sem gerar N+1 consultas; links devem apontar à própria API, nunca ao bucket ou a uma URL com credencial.
- [ ] **Step 6: Rodar testes focados de resource e toda a suíte backend** com `cd backend; $env:JAVA_HOME='C:\Program Files\Java\jdk-25.0.2'; .\mvnw.cmd test`.

## Task 4: Gestão de imagens no Angular administrativo

**Files:** criar `veiculo-imagens-api.service.ts`, componente `veiculo-imagens` e testes; atualizar `api.models.ts`, `admin-workspace.ts` e `.html`.

**Interfaces:** `VeiculoImagensApiService.listar(veiculoId)`, `.enviar(veiculoId, file: File)`, `.excluir(veiculoId, imagemId)` retornam `Observable` dos DTOs; upload cria `FormData` e não define manualmente `Content-Type`.

- [ ] **Step 1: Escrever testes do serviço Angular** verificando paths, multipart `FormData`, listagem, exclusão e envio do JWT pelo interceptor existente.
- [ ] **Step 2: Escrever testes do componente** para seleção múltipla, validação imediata de tamanho/MIME, estado de progresso/erro, lista vazia, exclusão confirmada e anúncio acessível do resultado.
- [ ] **Step 3: Rodar os testes focados e observar falha** antes de implementar o serviço/componente.
- [ ] **Step 4: Implementar componente standalone com Reactive Forms, signals e `OnPush`** para upload JPEG/PNG/WebP de até 5 MiB e gerenciamento de capa/ordem, sempre tratando a API como autoridade de validação.
- [ ] **Step 5: Integrar o componente aos detalhes administrativos do veículo** já abertos pela tabela; manter o formulário de NF de entrada responsável pela criação do veículo, sem duplicar o cadastro.
- [ ] **Step 6: Rodar testes focados e `cd frontend; npm test -- --watch=false; npm run build`**.

## Task 5: Exibir no catálogo e verificação ponta a ponta

**Files:** atualizar `catalogo-api.service.ts`, `catalogo.ts`, `catalogo.html`, `catalogo.scss` e `catalogo.spec.ts`; adicionar `docs/api/imagens-produto.md`, atualizar `README.md` e `.env.example`.

**Interfaces:** `VeiculoCatalogo` passa a incluir `imagens: { id: number; url: string; principal: boolean; alt: string }[]`; a função local `imagem(id)` continua somente como fallback quando `imagens` estiver vazia ou falhar a imagem.

- [ ] **Step 1: Escrever testes de catálogo** para imagem principal renderizada, múltiplas imagens acessíveis, ausência de imagens usando fallback, carregamento lazy e falha de carregamento com fallback.
- [ ] **Step 2: Rodar o teste e confirmar falha** para o contrato atual sem imagens.
- [ ] **Step 3: Implementar resposta tipada e atualização do template** para mostrar imagem principal no card e galeria acessível no detalhe/modal do veículo, com `alt` adequado; preservar as ilustrações em veículos sem upload.
- [ ] **Step 4: Documentar setup AWS**: região `us-east-2`, bucket pelo nome, região via `AWS_REGION`, perfil via `AWS_PROFILE`, configuração de credenciais temporárias AWS CLI (`aws login --profile ...` quando aplicável), policy IAM limitada a `s3:PutObject`, `s3:GetObject`, `s3:DeleteObject` em `arn:aws:s3:::<bucket>/produtos/*`, sem política pública; não incluir chaves reais.
- [ ] **Step 5: Documentar migration, limites, endpoints, política de exclusão, execução local e smoke test opcional** que envia/lista/recupera/remove uma imagem no bucket do usuário.
- [ ] **Step 6: Rodar suíte completa backend e frontend**; confirmar que os testes comuns não usam AWS real, que build do Angular funciona e que o smoke test manual só é habilitado quando o usuário fornece bucket e sessão válidos.

## Verificação final / critérios de aceite

- Upload multipart autenticado funciona somente para administrador; arquivos inválidos ou acima de 5 MiB são rejeitados pelo backend.
- Imagens são gravadas no bucket AWS privado da região `us-east-2`; o PostgreSQL mantém metadata e chave, nunca os bytes.
- Rotas públicas recuperam conteúdo apenas para veículo do catálogo; rota administrativa permite download como anexo; nenhuma rota revela credenciais ou URL do bucket.
- Angular permite selecionar/upload/exibir/excluir imagens; catálogo renderiza imagens reais e mantém fallback para veículos sem foto.
- Exclusão direta apaga S3 e metadata com falha controlada; remoção de veículo via exclusão de NF trata imagens associadas antes de apagar o veículo.
- Aplicação não necessita de segredos no código nem de permissões S3 globais; migration e setup ficam documentados.
- `backend: .\mvnw.cmd test` e `frontend: npm test -- --watch=false; npm run build` passam.
