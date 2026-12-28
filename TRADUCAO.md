# Nota para IAs e quem editar o audix (NÃO publicar)
Nenhum texto novo pode ficar sem pt, en e es.
- Java: use Idioma.t(contexto, pt, en, es).
- Comando de voz novo: adicione as frases em `__frases` (assets/motor.js).
- .audix: nome traduzido com `var nomes = { en: "...", es: "..." };`
- Respostas, perguntas, nomes e documentação dos comandos originais: assets/traducao.json.

Textos do app: use `Idioma.t(context, R.string.id)` e adicione o id em `res/values`, `values-pt` e `values-es`.
