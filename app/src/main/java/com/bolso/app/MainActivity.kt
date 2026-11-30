package com.bolso.app

import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

// ---------- Banco de dados local (Room / SQLite) ----------
@Entity(tableName = "transacoes")
data class Transacao(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val descricao: String,
    val valor: Double,
    val receita: Boolean,
    val categoria: String,
    val data: Long = System.currentTimeMillis()
)

@Dao
interface TransacaoDao {
    @Query("SELECT * FROM transacoes ORDER BY data DESC") fun todas(): Flow<List<Transacao>>
    @Insert suspend fun inserir(t: Transacao)
    @Delete suspend fun apagar(t: Transacao)
}

@Database(entities = [Transacao::class], version = 1, exportSchema = false)
abstract class Db : RoomDatabase() {
    abstract fun dao(): TransacaoDao
    companion object { fun criar(c: Context) = Room.databaseBuilder(c, Db::class.java, "bolso.db").build() }
}

// ---------- ViewModel ----------
class VM(app: Application) : AndroidViewModel(app) {
    private val dao = Db.criar(app).dao()
    private val prefs = app.getSharedPreferences("bolso", Context.MODE_PRIVATE)
    val lista = dao.todas().stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val meta = MutableStateFlow(prefs.getFloat("meta", 0f).toDouble())

    fun add(t: Transacao) = viewModelScope.launch { dao.inserir(t) }
    fun del(t: Transacao) = viewModelScope.launch { dao.apagar(t) }
    fun setMeta(v: Double) { prefs.edit().putFloat("meta", v.toFloat()).apply(); meta.value = v }
}

// ---------- UI ----------
val reais: NumberFormat = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))
val categorias = listOf("Mercado", "Transporte", "Moradia", "Lazer", "Saúde", "Outros")
fun mesAno(t: Long) = SimpleDateFormat("yyyyMM", Locale.US).format(Date(t))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { Tela() } } }
    }
}

@Composable
fun Tela(vm: VM = viewModel()) {
    val lista by vm.lista.collectAsState()
    val meta by vm.meta.collectAsState()
    val hoje = mesAno(System.currentTimeMillis())
    val doMes = lista.filter { mesAno(it.data) == hoje }
    val receitas = doMes.filter { it.receita }.sumOf { it.valor }
    val gastos = doMes.filter { !it.receita }.sumOf { it.valor }
    val porCategoria = doMes.filter { !it.receita }.groupBy { it.categoria }
        .mapValues { e -> e.value.sumOf { it.valor } }.toList().sortedByDescending { it.second }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Bolso", fontSize = 28.sp, fontWeight = FontWeight.Bold) }
        item { Resumo(receitas, gastos, meta) { vm.setMeta(it) } }
        item { Formulario { vm.add(it) } }
        if (porCategoria.isNotEmpty()) item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Para onde foi o dinheiro", fontWeight = FontWeight.Bold)
                    porCategoria.forEach { (c, v) ->
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween) {
                            Text(c); Text(reais.format(v))
                        }
                    }
                }
            }
        }
        item { Text("Lançamentos", fontWeight = FontWeight.Bold) }
        items(lista, key = { it.id }) { t ->
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column {
                    Text(t.descricao)
                    Text("${t.categoria} • ${SimpleDateFormat("dd/MM", Locale.US).format(Date(t.data))}", fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text((if (t.receita) "+" else "-") + reais.format(t.valor),
                        color = if (t.receita) Color(0xFF2E7D32) else Color(0xFFC62828))
                    TextButton(onClick = { vm.del(t) }) { Text("✕") }
                }
            }
        }
    }
}

@Composable
fun Resumo(receitas: Double, gastos: Double, meta: Double, onMeta: (Double) -> Unit) {
    var editar by remember { mutableStateOf(false) }
    var txt by remember { mutableStateOf("") }
    val saldo = receitas - gastos
    val uso = if (meta > 0) (gastos / meta).toFloat() else 0f
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Saldo do mês")
            Text(reais.format(saldo), fontSize = 32.sp, fontWeight = FontWeight.Bold,
                color = if (saldo >= 0) Color(0xFF2E7D32) else Color(0xFFC62828))
            Text("Receitas ${reais.format(receitas)}  •  Gastos ${reais.format(gastos)}", fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            if (meta > 0) {
                LinearProgressIndicator(progress = { uso.coerceIn(0f, 1f) }, Modifier.fillMaxWidth(),
                    color = if (uso >= 1f) Color(0xFFC62828) else if (uso >= 0.8f) Color(0xFFF9A825) else Color(0xFF2E7D32))
                Text(when {
                    uso >= 1f -> "⚠️ Você estourou a meta de ${reais.format(meta)}!"
                    uso >= 0.8f -> "Atenção: ${(uso * 100).toInt()}% da meta usada. Restam ${reais.format(meta - gastos)}."
                    else -> "${(uso * 100).toInt()}% da meta usada. Restam ${reais.format(meta - gastos)}."
                }, fontSize = 13.sp)
            }
            if (editar) {
                OutlinedTextField(txt, { txt = it }, label = { Text("Meta de gastos do mês (R$)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                Button(onClick = { onMeta(txt.replace(",", ".").toDoubleOrNull() ?: 0.0); editar = false }) { Text("Salvar meta") }
            } else TextButton(onClick = { editar = true }) { Text(if (meta > 0) "Alterar meta" else "Definir meta de gastos") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Formulario(onAdd: (Transacao) -> Unit) {
    var desc by remember { mutableStateOf("") }
    var valor by remember { mutableStateOf("") }
    var receita by remember { mutableStateOf(false) }
    var cat by remember { mutableStateOf(categorias[0]) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Novo lançamento", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!receita, { receita = false }, { Text("Gasto") })
                FilterChip(receita, { receita = true }, { Text("Receita") })
            }
            OutlinedTextField(desc, { desc = it }, label = { Text("Descrição") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(valor, { valor = it }, label = { Text("Valor (R$)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            if (!receita) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                categorias.forEach { c -> FilterChip(cat == c, { cat = c }, { Text(c) }) }
            }
            Button(onClick = {
                val v = valor.replace(",", ".").toDoubleOrNull()
                if (v != null && v > 0 && desc.isNotBlank()) {
                    onAdd(Transacao(descricao = desc.trim(), valor = v, receita = receita, categoria = if (receita) "Receita" else cat))
                    desc = ""; valor = ""
                }
            }, Modifier.fillMaxWidth()) { Text("Adicionar") }
        }
    }
}
