package com.example.appreservasnovo

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import android.app.DatePickerDialog
import java.util.Calendar
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            App()
        }
    }
}

data class Reserva(
    val data: String,
    val horario: String,
    val nome: String,
    val email: String = "",
    val status: String,
    val usuarioId: String = "",
    val local: String = ""
)

@Composable
fun App() {
    val context = LocalContext.current

    var telaAtual by remember { mutableStateOf("login") }
    var localSelecionado by remember { mutableStateOf("") }
    var tipoUsuario by remember { mutableStateOf("") }
    var usuarioNome by remember { mutableStateOf("") }
    var usuarioEmail by remember { mutableStateOf("") }

    val reservas = remember {
        mutableStateMapOf<String, MutableList<Reserva>>()
    }

    val reservasVersion = remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("reservas", Context.MODE_PRIVATE)
        val dados = prefs.getString("dados", "") ?: ""
        val emailPrefs = context.getSharedPreferences("usuario", Context.MODE_PRIVATE)
        usuarioEmail = emailPrefs.getString("email", "") ?: ""

        if (dados.isNotEmpty()) {
            val itens = dados.split("|")
            itens.forEach { item ->
                val partes = item.split(";")
                if (partes.size >= 5) {
                    val local = partes[0]
                    val reserva = Reserva(
                        data = partes[1],
                        horario = partes[2],
                        nome = partes[3],
                        email = if (partes.size > 5) partes[5] else "",
                        status = partes[4],
                        usuarioId = if (partes.size > 6) partes[6] else partes[3],
                        local = local
                    )
                    reservas.getOrPut(local) { mutableListOf() }.add(reserva)
                }
            }
        }
        reservasVersion.intValue++
    }

    val totalPendentes = remember { mutableStateOf(0) }
    val pendentesPorLocal = remember { mutableStateOf(mapOf<String, Int>()) }
    val todasPendentes = remember { mutableStateOf(listOf<Reserva>()) }

    LaunchedEffect(reservas, reservasVersion.intValue) {
        var count = 0
        val localCount = mutableMapOf<String, Int>()
        val pendentesList = mutableListOf<Reserva>()

        reservas.forEach { (local, lista) ->
            val pendentes = lista.filter { it.status == "pendente" }
            pendentesList.addAll(pendentes.map { it.copy(local = local) })
            count += pendentes.size
            localCount[local] = pendentes.size
        }
        totalPendentes.value = count
        pendentesPorLocal.value = localCount
        todasPendentes.value = pendentesList.sortedBy { "${it.data} ${it.horario}" }
    }

    fun salvarDados() {
        val prefs = context.getSharedPreferences("reservas", Context.MODE_PRIVATE)
        val lista = mutableListOf<String>()

        reservas.forEach { (local, itens) ->
            itens.forEach { reserva ->
                if (reserva.status != "cancelada") {
                    lista.add("$local;${reserva.data};${reserva.horario};${reserva.nome};${reserva.status};${reserva.email};${reserva.usuarioId}")
                }
            }
        }

        val dados = lista.joinToString("|")
        prefs.edit().putString("dados", dados).apply()

        if (usuarioEmail.isNotBlank() && tipoUsuario == "usuario") {
            val emailPrefs = context.getSharedPreferences("usuario", Context.MODE_PRIVATE)
            emailPrefs.edit().putString("email", usuarioEmail).apply()
        }

        reservasVersion.intValue++
    }

    fun contarHorasDoUsuario(data: String, usuarioId: String): Int {
        var totalHoras = 0
        reservas.values.forEach { lista ->
            lista.filter {
                it.data == data &&
                        it.usuarioId == usuarioId &&
                        (it.status == "confirmada" || it.status == "pendente")
            }.forEach {
                totalHoras += 1
            }
        }
        return totalHoras
    }

    fun enviarEmailConfirmacao(reserva: Reserva, local: String) {
        val assunto = "✅ Reserva Confirmada - UENF Educação Física"

        val mensagem = """
Olá ${reserva.nome},

Sua reserva foi confirmada!

📍 Local: $local
📅 Data: ${reserva.data}
⏰ Horário: ${reserva.horario}

Para a retirada e devolução das chaves da quadra (CCH ou E1), dirija-se à recepção correspondente com sua autorização nos horários agendados durante a semana.

Para reservas em finais de semana, a retirada das chaves deve ser feita na sexta-feira, até as 21h30, e a devolução na segunda-feira, preferencialmente antes das 7h da manhã.

Em caso de feriados, as chaves devem ser retiradas no último dia útil anterior, até as 21h30, e devolvidas no primeiro dia útil após o feriado, antes das 7h da manhã.

---
Sistema de Reservas - UENF Educação Física
        """.trimIndent()

        try {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:")
                putExtra(
                    Intent.EXTRA_EMAIL, arrayOf(reserva.email, "edfisica.proac@uenf.br")
                )
                putExtra(Intent.EXTRA_SUBJECT, assunto)
                putExtra(Intent.EXTRA_TEXT, mensagem)
            }

            context.startActivity(Intent.createChooser(intent, "Enviar e-mail"))

        } catch (e: Exception) {
            android.widget.Toast.makeText(
                context, "Erro ao enviar email", android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun enviarEmailRecusa(reserva: Reserva, local: String) {
        val assunto = "❌ Reserva NÃO autorizada - UENF Educação Física"

        val mensagem = """
Olá ${reserva.nome},

Sua solicitação de reserva NÃO foi autorizada.

📍 Local: $local
📅 Data: ${reserva.data}
⏰ Horário: ${reserva.horario}

Para mais informações, entre em contato com a PROAC.

---
Sistema de Reservas - UENF Educação Física
        """.trimIndent()

        try {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:")
                putExtra(
                    Intent.EXTRA_EMAIL, arrayOf(reserva.email, "edfisica.proac@uenf.br")
                )
                putExtra(Intent.EXTRA_SUBJECT, assunto)
                putExtra(Intent.EXTRA_TEXT, mensagem)
            }

            context.startActivity(Intent.createChooser(intent, "Enviar e-mail"))

        } catch (e: Exception) {
            android.widget.Toast.makeText(
                context, "Erro ao enviar email", android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    when (telaAtual) {

        "login" -> TelaLogin(
            onLogin = { tipo, nome, email ->
                tipoUsuario = tipo
                usuarioNome = nome
                usuarioEmail = email
                telaAtual = "inicio"
            }
        )

        "inicio" -> TelaInicial(
            onLocalSelecionado = { local ->
                localSelecionado = local
                telaAtual = "horarios"
            },
            onVerPendentes = {
                telaAtual = "pendentes"
            },
            onVerRelatorios = {
                telaAtual = "relatorios"
            },
            tipoUsuario = tipoUsuario,
            usuarioNome = usuarioNome,
            totalPendentes = totalPendentes.value
        )

        "horarios" -> TelaHorarios(
            local = localSelecionado,
            reservas = reservas,
            tipoUsuario = tipoUsuario,
            usuarioNome = usuarioNome,
            usuarioEmail = usuarioEmail,
            onReservar = { reserva: Reserva ->
                val lista = reservas.getOrPut(localSelecionado) { mutableListOf() }
                lista.removeAll {
                    it.data == reserva.data &&
                            it.horario == reserva.horario &&
                            it.usuarioId == reserva.usuarioId
                }
                lista.add(reserva)
                salvarDados()
            },
            onConfirmarReserva = { reserva: Reserva, novoStatus: String ->
                val lista = reservas[localSelecionado] ?: return@TelaHorarios
                val index = lista.indexOfFirst {
                    it.data == reserva.data &&
                            it.horario == reserva.horario &&
                            it.nome == reserva.nome
                }
                if (index != -1) {
                    val atualizada = lista[index].copy(status = novoStatus)
                    lista[index] = atualizada
                    salvarDados()

                    if (atualizada.email.isNotBlank()) {
                        if (novoStatus == "confirmada") {
                            enviarEmailConfirmacao(atualizada, localSelecionado)
                            android.widget.Toast.makeText(
                                context,
                                "✅ Reserva confirmada e email enviado!",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        } else if (novoStatus == "recusada") {
                            enviarEmailRecusa(atualizada, localSelecionado)
                            android.widget.Toast.makeText(
                                context,
                                "❌ Reserva recusada e email enviado!",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            },
            onCancelarReserva = { reserva: Reserva ->
                val lista = reservas[localSelecionado] ?: return@TelaHorarios
                val index = lista.indexOfFirst {
                    it.data == reserva.data &&
                            it.horario == reserva.horario &&
                            it.nome == reserva.nome
                }
                if (index != -1) {
                    lista.removeAt(index)
                    salvarDados()
                    android.widget.Toast.makeText(
                        context,
                        "Reserva cancelada com sucesso!",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onVoltar = {
                telaAtual = "inicio"
            },
            contarHorasDoUsuario = { data: String, usuarioId: String ->
                contarHorasDoUsuario(data, usuarioId)
            }
        )

        "pendentes" -> TelaPendentes(
            reservasPendentes = todasPendentes.value,
            onConfirmar = { reserva ->
                val lista = reservas[reserva.local] ?: return@TelaPendentes
                val index = lista.indexOfFirst {
                    it.data == reserva.data &&
                            it.horario == reserva.horario &&
                            it.nome == reserva.nome
                }
                if (index != -1) {
                    val atualizada = lista[index].copy(status = "confirmada")
                    lista[index] = atualizada
                    salvarDados()
                    enviarEmailConfirmacao(atualizada, reserva.local)
                    android.widget.Toast.makeText(
                        context,
                        "✅ Reserva confirmada e email enviado!",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            },
            onRecusar = { reserva ->
                val lista = reservas[reserva.local] ?: return@TelaPendentes
                val index = lista.indexOfFirst {
                    it.data == reserva.data &&
                            it.horario == reserva.horario &&
                            it.nome == reserva.nome
                }
                if (index != -1) {
                    val atualizada = lista[index].copy(status = "recusada")
                    lista[index] = atualizada
                    salvarDados()
                    enviarEmailRecusa(atualizada, reserva.local)
                    android.widget.Toast.makeText(
                        context,
                        "❌ Reserva recusada e email enviado!",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            },
            onVoltar = {
                telaAtual = "inicio"
            }
        )

        "relatorios" -> TelaRelatorios(
            reservas = reservas,
            tipoUsuario = tipoUsuario,
            usuarioNome = usuarioNome,
            onVoltar = {
                telaAtual = "inicio"
            }
        )
    }
}

@Composable
fun TelaLogin(onLogin: (String, String, String) -> Unit) {
    var adminPassword by remember { mutableStateOf("") }
    var mostrarErro by remember { mutableStateOf(false) }
    var nomeUsuario by remember { mutableStateOf("") }
    var emailUsuario by remember { mutableStateOf("") }
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Default.DateRange,
            contentDescription = "Logo",
            modifier = Modifier.size(80.dp),
            tint = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text("Sistema de Reservas", style = MaterialTheme.typography.headlineMedium)
        Text("UENF - Educação Física", style = MaterialTheme.typography.bodyMedium)

        Spacer(modifier = Modifier.height(32.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text("Acesso Administrador", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = adminPassword,
                    onValueChange = {
                        adminPassword = it
                        mostrarErro = false
                    },
                    label = { Text("Senha") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    isError = mostrarErro
                )

                if (mostrarErro) {
                    Text(
                        text = "Senha incorreta!",
                        color = Color.Red,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = {
                        if (adminPassword == "@uenf#123") {
                            onLogin("admin", "Administrador", "")
                        } else {
                            mostrarErro = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF1976D2)
                    )
                ) {
                    Text("🔐 Entrar como Admin")
                }

                Spacer(modifier = Modifier.height(8.dp))

                TextButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:")
                            putExtra(Intent.EXTRA_EMAIL, arrayOf("edfisica.proac@uenf.br"))
                            putExtra(Intent.EXTRA_SUBJECT, "RECUPERAÇÃO DE SENHA - App Reservas")
                            putExtra(Intent.EXTRA_TEXT, "Solicito nova senha para acesso ao Sistema de Reservas.")
                        }
                        context.startActivity(Intent.createChooser(intent, "Enviar e-mail"))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("🔓 Esqueci a senha do Admin", color = Color(0xFF1976D2))
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text("Acesso Usuário", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = nomeUsuario,
                    onValueChange = { nomeUsuario = it },
                    label = { Text("Nome Completo") },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = emailUsuario,
                    onValueChange = { emailUsuario = it },  // LINHA CORRIGIDA
                    label = { Text("E-mail (para receber confirmações)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = {
                        if (nomeUsuario.isNotBlank() && emailUsuario.isNotBlank() && emailUsuario.contains("@")) {
                            onLogin("usuario", nomeUsuario, emailUsuario)
                        } else {
                            android.widget.Toast.makeText(
                                context,
                                "Preencha nome e e-mail válido",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = nomeUsuario.isNotBlank() && emailUsuario.isNotBlank() && emailUsuario.contains("@"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF388E3C)
                    )
                ) {
                    Text("👤 Entrar como Usuário")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaInicial(
    onLocalSelecionado: (String) -> Unit,
    onVerPendentes: () -> Unit,
    onVerRelatorios: () -> Unit,
    tipoUsuario: String,
    usuarioNome: String,
    totalPendentes: Int
) {
    val context = LocalContext.current
    val locais = listOf(
        "Quadra CCH", "Quadra E1", "Quadra de Areia", "Campo Society", "Campo de Futebol"
    )

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Sistema de Reservas") }, actions = {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (tipoUsuario == "admin") Icons.Default.Star else Icons.Default.Person,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (tipoUsuario == "admin") "Admin" else usuarioNome,
                        modifier = Modifier.padding(end = 16.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            })
        }) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
        ) {
            if (tipoUsuario == "admin" && totalPendentes > 0) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFFFFF9C4)
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = Color(0xFFF57C00),
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "⚠️ $totalPendentes solicitação(ões) pendente(s)!",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFF57C00)
                            )
                            Text(
                                text = "Use o botão abaixo para visualizar",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            Text(
                text = "Escolha o local",
                style = MaterialTheme.typography.headlineSmall
            )

            Spacer(modifier = Modifier.height(16.dp))

            locais.forEach { local ->
                Button(
                    onClick = { onLocalSelecionado(local) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LocationOn, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(local)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (tipoUsuario == "admin") {
                Button(
                    onClick = { onVerPendentes() },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFF57C00)
                    )
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Ver Solicitações Pendentes ($totalPendentes)")
                }

                Spacer(modifier = Modifier.height(12.dp))
            }

            Button(
                onClick = { onVerRelatorios() },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF9C27B0)
                )
            ) {
                Icon(Icons.Default.List, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Ver Relatórios")
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        data = Uri.parse("https://calendar.google.com/calendar/u/0/embed?src=edfisica.proac@uenf.br&color=%231F77B4&ctz=America/Sao_Paulo&mode=WEEK&startOfWeek=monday")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF2196F3)
                )
            ) {
                Icon(Icons.Default.DateRange, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Calendário Oficial")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaHorarios(
    local: String,
    reservas: MutableMap<String, MutableList<Reserva>>,
    tipoUsuario: String,
    usuarioNome: String,
    usuarioEmail: String,
    onReservar: (Reserva) -> Unit,
    onConfirmarReserva: (Reserva, String) -> Unit,
    onCancelarReserva: (Reserva) -> Unit,
    onVoltar: () -> Unit,
    contarHorasDoUsuario: (String, String) -> Int
) {
    val calendar = Calendar.getInstance()
    val context = LocalContext.current

    var dataSelecionada by remember {
        mutableStateOf(
            String.format(
                "%02d/%02d/%d",
                calendar.get(Calendar.DAY_OF_MONTH),
                calendar.get(Calendar.MONTH) + 1,
                calendar.get(Calendar.YEAR)
            )
        )
    }

    val horarios = listOf(
        "08:00", "09:00", "10:00",
        "11:00", "14:00", "15:00",
        "16:00", "17:00"
    )

    val refreshTrigger = remember { mutableStateOf(0) }

    fun atualizarTela() {
        refreshTrigger.value++
    }

    fun getReserva(data: String, horario: String): Reserva? {
        return reservas[local]?.find { it.data == data && it.horario == horario }
    }

    fun podeSolicitar(data: String, usuarioId: String, horas: Int = 1): Boolean {
        val horasUsadas = contarHorasDoUsuario(data, usuarioId)
        val limite = 4
        return (horasUsadas + horas) <= limite
    }

    fun mostrarAlertaLimite() {
        android.app.AlertDialog.Builder(context)
            .setTitle("⚠️ Limite atingido")
            .setMessage("Você já atingiu o limite de 4 horas de reservas para este dia.\n\nNão é possível fazer mais reservas hoje.")
            .setPositiveButton("OK", null)
            .show()
    }

    fun adicionarAoCalendario(data: String, horario: String, local: String) {
        try {
            val partes = data.split("/")
            val dataFormatada = "${partes[2]}-${partes[1].padStart(2, '0')}-${partes[0].padStart(2, '0')}"
            val url = "https://calendar.google.com/calendar/r/week?date=$dataFormatada"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            android.widget.Toast.makeText(context, "Adicione o evento no calendário para $data às $horario", android.widget.Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            android.widget.Toast.makeText(context, "Instale o Google Calendar", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    fun abrirCalendarioNaData(dataReserva: String) {
        try {
            val partes = dataReserva.split("/")
            if (partes.size == 3) {
                val dia = partes[0].padStart(2, '0')
                val mes = partes[1].padStart(2, '0')
                val ano = partes[2]
                val dataFormatada = "$ano-$mes-$dia"

                val url = "https://calendar.google.com/calendar/r/week?date=$dataFormatada"
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
        } catch (e: Exception) {
            android.widget.Toast.makeText(context, "Erro ao abrir calendário", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Agenda - $local") },
                navigationIcon = {
                    IconButton(onClick = onVoltar) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                    }
                }
            )
        }
    ) { padding ->

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            item {
                Button(
                    onClick = {
                        val picker = DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                dataSelecionada = String.format("%02d/%02d/%d", d, m + 1, y)
                                atualizarTela()
                            },
                            calendar.get(Calendar.YEAR),
                            calendar.get(Calendar.MONTH),
                            calendar.get(Calendar.DAY_OF_MONTH)
                        )
                        picker.show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF607D8B)
                    )
                ) {
                    Icon(Icons.Default.DateRange, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Selecionar data")
                }
            }

            item {
                Text("Data: $dataSelecionada", fontWeight = FontWeight.Bold)

                if (tipoUsuario == "usuario") {
                    val horasUsadas = contarHorasDoUsuario(dataSelecionada, usuarioNome)
                    val corHoras = if (horasUsadas >= 4) Color.Red else Color(0xFF4CAF50)
                    Text(
                        text = "📊 Horas reservadas hoje: $horasUsadas / 4",
                        color = corHoras,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            items(horarios) { horario ->

                val reserva = getReserva(dataSelecionada, horario)
                val status = reserva?.status ?: ""

                val cor = when (status) {
                    "confirmada" -> Color(0xFFC8E6C9)
                    "pendente" -> Color(0xFFFFF9C4)
                    "recusada" -> Color(0xFFFFCDD2)
                    else -> MaterialTheme.colorScheme.surface
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = cor)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // >>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>>
                            // VERSÃO CORRIGIDA - USANDO SÓ TEXTO E EMOJIS (SEM ÍCONES)
                            // <<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<<
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    horario,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = MaterialTheme.typography.titleMedium.fontSize
                                )

                                // Emoji ✅ para reservas confirmadas
                                if (reserva?.status == "confirmada") {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("✅", fontSize = MaterialTheme.typography.titleMedium.fontSize)
                                }
                                // Emoji ⏳ para reservas pendentes
                                if (reserva?.status == "pendente") {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("⏳", fontSize = MaterialTheme.typography.titleMedium.fontSize)
                                }
                            }

                            if (reserva != null) {
                                Text(
                                    when (status) {
                                        "pendente" -> "⏳ Pendente"
                                        "confirmada" -> "✅ Confirmada"
                                        "recusada" -> "❌ Recusada"
                                        else -> ""
                                    },
                                    color = when (status) {
                                        "pendente" -> Color(0xFFF57C00)
                                        "confirmada" -> Color(0xFF2E7D32)
                                        "recusada" -> Color(0xFFC62828)
                                        else -> Color.Unspecified
                                    }
                                )
                            }
                        }

                        if (tipoUsuario == "admin" && reserva != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Divider()
                            Spacer(modifier = Modifier.height(8.dp))
                            Column {
                                Text(
                                    "👤 Solicitante: ${reserva.nome}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (reserva.email.isNotBlank()) {
                                    Text(
                                        "📧 ${reserva.email}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }

                                Button(
                                    onClick = { abrirCalendarioNaData(reserva.data) },
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF2196F3)
                                    )
                                ) {
                                    Icon(Icons.Default.DateRange, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Ver no Calendário - ${reserva.data}")
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        when (tipoUsuario) {
                            "admin" -> {
                                when {
                                    reserva != null && status == "pendente" -> {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    onConfirmarReserva(reserva, "confirmada")
                                                    atualizarTela()
                                                },
                                                modifier = Modifier.weight(1f),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = Color(0xFF4CAF50)
                                                )
                                            ) {
                                                Icon(Icons.Default.Check, contentDescription = null)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Confirmar")
                                            }

                                            Button(
                                                onClick = {
                                                    onConfirmarReserva(reserva, "recusada")
                                                    atualizarTela()
                                                },
                                                modifier = Modifier.weight(1f),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = Color(0xFFF44336)
                                                )
                                            ) {
                                                Icon(Icons.Default.Close, contentDescription = null)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Recusar")
                                            }
                                        }
                                    }
                                    reserva != null -> {
                                        Text(
                                            "Status: ${status.uppercase()}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = when (status) {
                                                "confirmada" -> Color(0xFF4CAF50)
                                                "recusada" -> Color(0xFFF44336)
                                                else -> Color.Unspecified
                                            }
                                        )
                                    }
                                    reserva == null -> {
                                        Button(
                                            onClick = {
                                                onReservar(
                                                    Reserva(
                                                        dataSelecionada,
                                                        horario,
                                                        usuarioNome,
                                                        usuarioEmail,
                                                        "confirmada",
                                                        usuarioNome
                                                    )
                                                )
                                                atualizarTela()
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF2196F3)
                                            )
                                        ) {
                                            Icon(Icons.Default.AddCircle, contentDescription = null)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Reservar (Admin)")
                                        }
                                    }
                                }
                            }

                            "usuario" -> {
                                when {
                                    reserva != null && reserva.nome == usuarioNome -> {
                                        Column {
                                            Text(
                                                "Status: ${status.uppercase()}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = when (status) {
                                                    "pendente" -> Color(0xFFF57C00)
                                                    "confirmada" -> Color(0xFF4CAF50)
                                                    "recusada" -> Color(0xFFF44336)
                                                    else -> Color.Unspecified
                                                }
                                            )
                                            if (status == "confirmada") {
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Button(
                                                    onClick = {
                                                        adicionarAoCalendario(reserva.data, reserva.horario, local)
                                                    },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = Color(0xFF2196F3)
                                                    )
                                                ) {
                                                    Icon(Icons.Default.DateRange, contentDescription = null)
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Adicionar ao Calendário")
                                                }
                                            }
                                            if (status == "pendente" || status == "confirmada") {
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Button(
                                                    onClick = {
                                                        onCancelarReserva(reserva)
                                                        atualizarTela()
                                                    },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = Color(0xFFF44336)
                                                    )
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = null)
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Cancelar Reserva")
                                                }
                                            }
                                        }
                                    }
                                    reserva == null -> {
                                        Button(
                                            onClick = {
                                                if (podeSolicitar(dataSelecionada, usuarioNome, 1)) {
                                                    android.widget.Toast.makeText(
                                                        context,
                                                        "✅ Solicitação enviada! Aguarde confirmação.",
                                                        android.widget.Toast.LENGTH_SHORT
                                                    ).show()

                                                    onReservar(
                                                        Reserva(
                                                            dataSelecionada,
                                                            horario,
                                                            usuarioNome,
                                                            usuarioEmail,
                                                            "pendente",
                                                            usuarioNome
                                                        )
                                                    )
                                                    atualizarTela()
                                                } else {
                                                    mostrarAlertaLimite()
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFFFF9800)
                                            )
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Solicitar Reserva")
                                        }
                                    }
                                    reserva != null && reserva.nome != usuarioNome -> {
                                        Text(
                                            "Horário ocupado",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color(0xFFF44336)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TelaPendentes(
    reservasPendentes: List<Reserva>,
    onConfirmar: (Reserva) -> Unit,
    onRecusar: (Reserva) -> Unit,
    onVoltar: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onVoltar) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Solicitações Pendentes",
                style = MaterialTheme.typography.headlineMedium
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (reservasPendentes.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9))
            ) {
                Column(
                    modifier = Modifier.padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = Color(0xFF4CAF50)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Nenhuma solicitação pendente!",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFF2E7D32)
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(reservasPendentes) { reserva ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFFFFF9C4)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Text(
                                "📍 ${reserva.local}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFF57C00)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("📅 Data: ${reserva.data}")
                            Text("⏰ Horário: ${reserva.horario}")
                            Text("👤 Solicitante: ${reserva.nome}")
                            if (reserva.email.isNotBlank()) {
                                Text("📧 Email: ${reserva.email}")
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onConfirmar(reserva) },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF4CAF50)
                                    )
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Confirmar")
                                }

                                Button(
                                    onClick = { onRecusar(reserva) },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFFF44336)
                                    )
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Recusar")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TelaRelatorios(
    reservas: MutableMap<String, MutableList<Reserva>>,
    tipoUsuario: String,
    usuarioNome: String,
    onVoltar: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onVoltar) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Relatório de Reservas",
                style = MaterialTheme.typography.headlineMedium
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (tipoUsuario == "admin") "Visão completa" else "Suas reservas",
            style = MaterialTheme.typography.bodyMedium
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (reservas.isEmpty()) {
            Text("Nenhuma reserva encontrada")
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                reservas.forEach { (local, lista) ->
                    val reservasFiltradas = if (tipoUsuario == "usuario") {
                        lista.filter { it.nome == usuarioNome && it.status != "cancelada" }
                    } else {
                        lista.filter { it.status != "cancelada" }
                    }

                    if (reservasFiltradas.isNotEmpty()) {
                        item {
                            Text(
                                text = "📌 $local",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        items(reservasFiltradas) { reserva ->
                            val statusIcon = when (reserva.status) {
                                "pendente" -> "⏳"
                                "confirmada" -> "✓"
                                "recusada" -> "✗"
                                else -> "⊗"
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = when (reserva.status) {
                                        "pendente" -> Color(0xFFFFF9C4)
                                        "confirmada" -> Color(0xFFC8E6C9)
                                        "recusada" -> Color(0xFFFFCDD2)
                                        else -> MaterialTheme.colorScheme.surface
                                    }
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text("📅 ${reserva.data} - ${reserva.horario}")
                                            Text("👤 ${reserva.nome}")
                                            if (reserva.email.isNotBlank()) {
                                                Text("📧 ${reserva.email}")
                                            }
                                        }
                                        Text(
                                            "$statusIcon ${reserva.status}",
                                            color = when (reserva.status) {
                                                "pendente" -> Color(0xFFF57C00)
                                                "confirmada" -> Color(0xFF2E7D32)
                                                "recusada" -> Color(0xFFC62828)
                                                else -> Color.Unspecified
                                            },
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        item { Spacer(modifier = Modifier.height(8.dp)) }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = { onVoltar() },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF607D8B)
            )
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Voltar")
        }
    }
}