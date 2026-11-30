# Bolso 💰

App Android de controle financeiro pessoal que funciona **100% offline**.
Os dados ficam apenas no aparelho (SQLite via Room): sem login, sem anúncios, sem internet.

## Funcionalidades
- Registro de gastos e receitas com categoria
- Saldo do mês e resumo de gastos por categoria
- Meta mensal de gastos com alerta visual (verde → amarelo → vermelho)
- Layout responsivo: 1 coluna no celular, 2 colunas em tablet/modo paisagem, suporte a edge-to-edge e fonte grande

## Stack
Kotlin · Jetpack Compose (Material 3) · Room · ViewModel/StateFlow · minSdk 24

## Rodar localmente
Abra no Android Studio e clique em **Run**, ou:

```bash
./gradlew assembleDebug
# APK em app/build/outputs/apk/debug/
```

## Build automático (GitHub Actions)
- **Build** (`build.yml`): a cada push/PR na `main` gera o APK debug como artefato.
- **Release** (`release.yml`): ao criar uma tag `v*` gera o APK/AAB e publica em *Releases*.

```bash
git tag v1.0.0 && git push origin v1.0.0
```

### Assinatura de release (para Play Store)
1. Gere a keystore:
   ```bash
   keytool -genkey -v -keystore bolso.jks -keyalg RSA -keysize 2048 -validity 10000 -alias bolso
   ```
2. Converta para base64: `base64 -w0 bolso.jks`
3. Em **Settings → Secrets and variables → Actions** crie:
   `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`

Sem esses secrets, a tag publica apenas um APK debug. **Guarde a keystore em local seguro**: sem ela você não consegue atualizar o app na Play Store.

## Licença
MIT
