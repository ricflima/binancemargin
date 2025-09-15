# Binance Margin Level - WearOS Complication

## 📋 Visão Geral

Aplicativo WearOS avançado que monitora o nível de margem da Binance em tempo real através de complications no Galaxy Watch 7. O projeto combina integração com a API da Binance, visualização gráfica histórica e sistema de alertas por cores para oferecer monitoramento completo da margem diretamente no pulso.

### 🎯 Objetivo Principal
Fornecer aos traders uma ferramenta visual e intuitiva para monitoramento contínuo dos níveis de margem, permitindo ação rápida em situações críticas sem necessidade de acessar o celular ou computador.

## 🏗️ Arquitetura do Projeto

### 📁 Estrutura de Diretórios
```
app/src/main/java/com/seudominio/binancemargin/
├── data/                           # Camada de dados
│   ├── BinanceApi.kt              # Cliente API Retrofit
│   ├── BinanceRepository.kt       # Repositório principal
│   ├── BinanceRepositoryCompat.kt # Compatibilidade singleton
│   ├── Constants.kt               # Constantes globais
│   ├── MarginData.kt              # Modelo de dados
│   ├── MarginHistoryManager.kt    # Gerenciador histórico 24h
│   └── PreferencesManager.kt      # Configurações e cache
├── graphics/                       # Sistema gráfico
│   ├── ComplicationImageCache.kt   # Cache otimizado de imagens
│   └── MarginGraphRenderer.kt      # Renderização Canvas
├── services/                       # Serviços de complication
│   ├── EnhancedMarginComplicationService.kt  # Serviço avançado
│   └── MarginLevelComplicationService.kt     # Serviço básico
└── presentation/                   # Interface do usuário
    ├── MainActivity.kt            # Atividade principal
    └── theme/Theme.kt             # Tema da aplicação
```

## 🔧 Componentes Técnicos

### 1. 📊 Sistema de Dados Históricos (`MarginHistoryManager`)

**Responsabilidades:**
- Armazena até 24 pontos de dados (1 por hora) das últimas 24 horas
- Realiza análise de tendências das últimas 3 horas
- Calcula volatilidade e interpolação para gráficos suaves
- Persiste dados usando SharedPreferences com serialização customizada

**Funcionalidades-chave:**
```kotlin
// Adicionar novo ponto de dados
suspend fun addDataPoint(value: Float, timestamp: Long)

// Obter análise de tendência
fun getTrendAnalysis(): TrendAnalysis

// Dados interpolados para gráfico
fun getInterpolatedData(targetPoints: Int = 24): List<MarginDataPoint>

// Calcular volatilidade
fun getVolatility(): Float
```

**Formato de Dados:**
```
data class MarginDataPoint(
    val timestamp: Long,    // Unix timestamp
    val value: Float,       // Valor da margem
    val hour: Int          // Hora (0-23) para indexação
)
```

### 2. 🎨 Sistema Gráfico (`MarginGraphRenderer`)

**Capacidades de Renderização:**
- Canvas customizado com zonas de risco coloridas
- Gráficos de linha com pontos de dados destacados
- Gradientes e transparências para zones de segurança
- Texto dinâmico com informações de tendência
- Dimensões otimizadas para diferentes slots de complication

**Zonas Visuais:**
- **Verde (#1B4332)**: Zona Segura (≥ 2.0)
- **Amarelo (#FFB300)**: Zona Moderada (1.25 - 2.0)
- **Laranja (#F57C00)**: Zona Alta (1.1 - 1.25)
- **Vermelho (#C62828)**: Zona Crítica (≤ 1.1)

**Métodos Principais:**
```kotlin
// Renderizar gráfico completo
fun renderMarginGraph(
    historyData: List<MarginDataPoint>,
    currentValue: Float,
    trend: String,
    dataAge: Int
): Bitmap

// Versão simplificada para fallback
fun renderSimpleText(
    currentValue: Float,
    trend: String,
    dataAge: Int
): Bitmap
```

### 3. 🚀 Sistema de Cache (`ComplicationImageCache`)

**Arquitetura Híbrida:**
- **Cache em Memória**: LruCache com 1/8 da RAM disponível
- **Cache em Disco**: Até 50MB no diretório de cache da aplicação
- **Expiração Inteligente**: 5 minutos para dados críticos
- **Limpeza Automática**: Remove arquivos antigos automaticamente

**Chave de Cache:**
```kotlin
fun generateCacheKey(
    type: String,           // Tipo do gráfico
    currentValue: Float,    // Valor atual
    trend: String,          // Direção da tendência
    dataAge: Int,          // Idade dos dados
    historySize: Int,      // Tamanho do histórico
    themeHash: Int         // Hash das configurações
): String
```

### 4. 🔌 Integração API Binance (`BinanceApi`)

**Endpoint Utilizado:**
```
GET /sapi/v1/margin/account
```

**Autenticação HMAC-SHA256:**
```kotlin
private fun generateSignature(queryString: String): String {
    val mac = Mac.getInstance("HmacSHA256")
    val secretKeySpec = SecretKeySpec(secretKey.toByteArray(), "HmacSHA256")
    mac.init(secretKeySpec)
    return mac.doFinal(queryString.toByteArray()).joinToString("") {
        "%02x".format(it)
    }
}
```

**Modelo de Response:**
```kotlin
data class MarginAccountResponse(
    val marginLevel: String,        // Nível atual da margem
    val totalAssetOfBtc: String,   // Total de ativos em BTC
    val totalLiabilityOfBtc: String, // Total de passivos em BTC
    val totalNetAssetOfBtc: String   // Patrimônio líquido em BTC
)
```

## 🎯 Serviços de Complication

### 1. 🔥 EnhancedMarginComplicationService (Avançado)

**Tipos Suportados:**
- `PHOTO_IMAGE`: Gráfico completo para slot retangular principal
- `RANGED_VALUE`: Barra de progresso com gradiente de risco
- `LONG_TEXT`: Texto detalhado com tendência e idade dos dados
- `SHORT_TEXT`: Valor compacto para slots pequenos
- `GOAL_PROGRESS`: Progresso até zona segura

**Funcionalidades Avançadas:**
- Renderização gráfica com histórico de 24 horas
- Cache inteligente de imagens
- Análise de tendências em tempo real
- Suporte completo ao "Quadro de Informações Ultra"

### 2. 📱 MarginLevelComplicationService (Básico)

**Características:**
- Implementação mais simples sem gráficos
- Menor consumo de recursos
- Compatibilidade com rostos de relógio mais antigos
- Ideal para slots secundários

## 🎨 Sistema de Alertas Visuais

### 📊 Níveis de Risco

| Nível | Valor | Cor | Status | Ação Recomendada |
|-------|-------|-----|--------|------------------|
| **Seguro** | ≥ 2.0 | 🟢 Verde | Situação controlada | Monitoramento normal |
| **Moderado** | 1.25 - 2.0 | 🟡 Amarelo | Atenção necessária | Acompanhar mais de perto |
| **Alto** | 1.1 - 1.25 | 🟠 Laranja | Risco elevado | Considerar reduzir exposição |
| **Crítico** | 1.0 - 1.1 | 🔴 Vermelho | Risco crítico | Ação imediata necessária |
| **Liquidação** | ≤ 1.0 | 🔴 Vermelho Escuro | Liquidação iminente | Emergência |

### 📈 Indicadores de Tendência

- **↗️ Subindo**: Margem melhorando nas últimas 3 horas
- **↘️ Descendo**: Margem deteriorando nas últimas 3 horas
- **→ Estável**: Sem mudança significativa (< 5%)

**Cálculo de Tendência:**
```kotlin
data class TrendAnalysis(
    val direction: String,    // UP, DOWN, STABLE
    val strength: Float,      // 0.0 a 1.0 - força da tendência
    val description: String   // "Subindo 12%" ou "Descendo 8%"
)
```

## ⚙️ Configuração e Instalação

### 📋 Pré-requisitos
- Galaxy Watch 7 ou compatível com WearOS
- Android Studio ou ADB configurado
- Modo desenvolvedor ativado no relógio
- Chaves API da Binance com permissão de leitura

### 🚀 Processo de Build
```bash
# Limpar projeto
./gradlew clean

# Build debug
./gradlew assembleDebug

# Instalar no dispositivo
adb install app/build/outputs/apk/debug/app-debug.apk
```

### 🎯 Configuração no Relógio

1. **Acessar Configurações:**
   - Configurações → Rostos de relógio
   - Selecionar "Quadro de Informações Ultra"

2. **Configurar Complications:**
   - **Slot Principal (retangular)**: "Binance Margin (Gráficos)"
   - **Slots secundários**: "Binance Margin (Básico)" ou "Binance Margin (Gráficos)"

3. **Verificar Funcionamento:**
   - Aguardar primeira sincronização
   - Observar cores e valores
   - Verificar gráfico histórico após algumas horas

## 🔒 Considerações de Segurança

### ⚠️ Aviso Crítico
As chaves API estão atualmente **hardcoded** no código (`BinanceApi.kt`). Esta é uma **vulnerabilidade grave** de segurança.

### 🛡️ Ações Recomendadas para Produção

1. **Invalidar chaves atuais** na conta Binance
2. **Implementar armazenamento seguro:**
   ```kotlin
   // Usar SharedPreferences criptografadas
   val masterKey = MasterKey.Builder(context)
       .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
       .build()

   val encryptedPrefs = EncryptedSharedPreferences.create(
       context, "api_keys", masterKey,
       EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
       EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
   )
   ```

3. **Autenticação biométrica** para acesso às chaves
4. **Tela de configuração** para inserção segura das credenciais

## 📊 Monitoramento e Performance

### 🎯 Métricas de Cache
```kotlin
data class CacheStats(
    val memoryUsedBytes: Int,      // Uso de memória
    val memoryMaxBytes: Int,       // Limite de memória
    val memoryHitRate: Float,      // Taxa de acerto
    val diskUsedBytes: Long,       // Uso de disco
    val diskFiles: Int,            // Arquivos em disco
    val diskMaxBytes: Long         // Limite de disco
)
```

### ⚡ Otimizações Implementadas

1. **Cache Inteligente:**
   - Hit rate típico > 80%
   - Tempo de renderização < 100ms para cache hits
   - Limpeza automática de arquivos expirados

2. **Coroutines Otimizadas:**
   - IO operations em Dispatchers.IO
   - Rendering em Dispatchers.Default
   - UI updates em Main thread

3. **Gestão de Memória:**
   - LruCache auto-ajustável
   - Bitmap recycling automático
   - Cleanup em eventos onTrimMemory()

## 🔄 Fluxo de Dados

```mermaid
graph TD
    A[API Binance] -->|Fetch Data| B[BinanceRepository]
    B -->|Process| C[MarginData]
    C -->|Store| D[MarginHistoryManager]
    D -->|Historical Data| E[MarginGraphRenderer]
    C -->|Current Value| E
    E -->|Generate Bitmap| F[ComplicationImageCache]
    F -->|Cached Image| G[EnhancedMarginComplicationService]
    G -->|Display| H[Watch Face]
    D -->|Trend Analysis| G
    I[PreferencesManager] -->|Settings| E
    I -->|Thresholds| G
```

## 📱 Compatibilidade

### ✅ Testado e Funcionando
- **Galaxy Watch 7**: Funcionamento completo
- **WearOS 4.0+**: Todas as funcionalidades
- **"Quadro de Informações Ultra"**: Otimizado especificamente

### 🔄 Compatibilidade Parcial
- **WearOS 3.0+**: Funcionalidades básicas
- **Outros watch faces**: Slots limitados
- **Smartwatches não-Samsung**: Funcionalidade reduzida

## 🐛 Troubleshooting

### 🔍 Problemas Comuns

**Complication não aparece:**
```bash
# Verificar instalação
adb shell pm list packages | grep binancemargin

# Ver logs
adb logcat | grep "MarginComplicationService"
```

**Erro de API:**
- Verificar conectividade de rede no relógio
- Confirmar validade das chaves API
- Checar se as permissões da API estão corretas

**Gráficos não carregam:**
- Limpar cache da aplicação
- Verificar espaço de armazenamento no relógio
- Reiniciar serviço de complications

### 📋 Logs Importantes
```kotlin
// Tags para filtrar logs
"MarginComplicationService"      // Serviço básico
"EnhancedMarginService"         // Serviço avançado
"MarginGraphRenderer"           // Renderização
"ComplicationImageCache"        // Sistema de cache
"MarginHistoryManager"          // Dados históricos
```

## 🚀 Roadmap e Melhorias Futuras

### 🎯 Próximas Versões

**v2.0 - Segurança e UX:**
- [ ] Interface de configuração de chaves API
- [ ] Armazenamento criptografado de credenciais
- [ ] Autenticação biométrica
- [ ] Múltiplas contas Binance

**v2.1 - Funcionalidades Avançadas:**
- [ ] Alertas personalizáveis por nível
- [ ] Histórico estendido (7 dias)
- [ ] Múltiplos assets de margem
- [ ] Sincronização com smartphone

**v2.2 - Análise Avançada:**
- [ ] Machine learning para predição de tendências
- [ ] Correlação com indicadores de mercado
- [ ] Backtesting de estratégias
- [ ] Relatórios de performance

### 🛠️ Melhorias Técnicas
- [ ] Migração para Jetpack Compose for Wear
- [ ] Testes unitários e de integração
- [ ] CI/CD automatizado
- [ ] Métricas de uso e crash reporting

## 📄 Licença e Contribuições

Este projeto foi desenvolvido para uso pessoal e educacional. Para uso em produção, certifique-se de:

1. Implementar medidas de segurança adequadas
2. Cumprir os termos de uso da API Binance
3. Adicionar disclaimers apropriados sobre riscos de trading
4. Implementar logs de auditoria para transações

---

**Desenvolvido com ❤️ para traders que valorizam informação em tempo real no pulso.**