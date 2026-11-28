package com.yashpathak.saathi

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

private val inr: NumberFormat = NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN")).apply { maximumFractionDigits = 0 }
fun rupees(v: Double) = "₹" + inr.format(v)

private fun JSONArray?.objects(): List<JSONObject> = this?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } ?: emptyList()

fun greetingWord(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 4..11 -> "Suprabhat"
    in 12..16 -> "Namaste"
    else -> "Shubh sandhya"
}

/** Native home: today's numbers at a glance and one-tap actions that open the chat. */
@Composable
fun HomeScreen(store: Store, api: Api, onAction: (QuickAction) -> Unit, onExpired: () -> Unit) {
    val role = roleInfo(store.role)
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val path = when (role.key) { "shopkeeper" -> "/api/shop"; "professor" -> "/api/classes"; else -> "/api/student" }

    LaunchedEffect(reload) {
        error = null
        try { data = api.dashboard(path) } catch (e: ApiError) { if (e.expired) onExpired() else error = e.message }
    }

    Column(Modifier.fillMaxSize().background(Cream).verticalScroll(rememberScrollState())) {
        // gradient header with greeting
        Column(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Ink, Green)))
                .statusBarsPadding().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 56.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${greetingWord()} 🙏", color = Cream.copy(alpha = 0.75f), fontSize = 15.sp)
                    Text(store.name.ifBlank { "Saathi" }, color = Cream, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { reload++ }) { Icon(Icons.Default.Refresh, "Refresh", tint = Cream) }
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.12f))
                .padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(role.icon, null, tint = Cream, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text("${role.title} · ${role.hindi}", color = Cream, fontSize = 12.sp)
            }
        }

        Column(Modifier.offset(y = (-40).dp).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val d = data
            when {
                error != null && d == null -> InfoCard(Icons.Default.CloudOff, "Data load nahi hua", error ?: "", "Dobara try karo") { reload++ }
                d == null -> Box(Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(22.dp)).background(Paper),
                    contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Green) }
                role.key == "shopkeeper" -> ShopHome(d)
                role.key == "professor" -> ProfessorHome(d)
                else -> StudentHome(d)
            }

            SectionTitle("Kya karna hai?")
            quickActions(role.key).chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { a -> ActionTile(a, Modifier.weight(1f)) { onAction(a) } }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Accent.copy(alpha = 0.1f)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Mic, null, tint = Accent)
                Spacer(Modifier.width(10.dp))
                Text("Chat mein mic dabake seedha bolo, Saathi samajh lega.", color = Ink, fontSize = 14.sp)
            }
        }
    }
}

// --- shopkeeper -----------------------------------------------------------------------------

@Composable
fun ShopHome(d: JSONObject) {
    val today = d.getJSONObject("today")
    // hero card
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Paper).border(1.dp, Sand, RoundedCornerShape(24.dp))
            .padding(20.dp),
    ) {
        Text("Aaj ki bikri", color = Muted, fontSize = 14.sp)
        Text(rupees(today.optDouble("sales")), fontSize = 38.sp, fontWeight = FontWeight.Bold, color = Ink)
        Text("${today.optInt("bills")} bill · cash ${rupees(today.optDouble("cash"))} · udhaar ${rupees(today.optDouble("credit_sales"))}",
            color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat("Payment mila", rupees(today.optDouble("received")), Icons.Default.SouthWest, Green, Modifier.weight(1f))
            MiniStat("Udhaar diya", rupees(today.optDouble("credit_given")), Icons.Default.NorthEast, Accent, Modifier.weight(1f))
        }
    }

    // dues banner
    val dues = today.optDouble("total_dues")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.horizontalGradient(listOf(Accent, Color(0xFFD08436))))
            .padding(18.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Kul baaki (udhaar)", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
            Text(rupees(dues), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("${today.optInt("customers_with_dues")} customers se lena hai", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
        }
        Box(Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.AccountBalanceWallet, null, tint = Color.White, modifier = Modifier.size(28.dp))
        }
    }

    // week chart
    val week = d.optJSONArray("week").objects()
    if (week.isNotEmpty()) {
        Panel("Pichhle 7 din ki bikri") { WeekBars(week.map { it.optString("day").take(3) to it.optDouble("sales") }) }
    }

    // low stock
    val low = d.optJSONArray("low_stock").objects()
    if (low.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Danger.copy(alpha = 0.08f)).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Warning, null, tint = Danger)
            Spacer(Modifier.width(10.dp))
            Text("Stock kam: " + low.joinToString { "${it.optString("name")} (${it.optString("stock")} ${it.optString("unit")})" },
                color = Danger, fontSize = 14.sp)
        }
    }

    // top dues
    val top = d.optJSONArray("dues").objects().take(5)
    Panel("Sabse zyada baaki") {
        if (top.isEmpty()) Text("Kisi ka paisa baaki nahi. 👍", color = Muted)
        top.forEachIndexed { i, c ->
            if (i > 0) HorizontalDivider(color = Sand, modifier = Modifier.padding(vertical = 8.dp))
            PersonRow(c.optString("customer"), rupees(c.optDouble("balance")), Accent)
        }
    }

    // recent bills
    val bills = d.optJSONArray("bills").objects().take(4)
    if (bills.isNotEmpty()) Panel("Haal ke bill") {
        bills.forEachIndexed { i, b ->
            if (i > 0) HorizontalDivider(color = Sand, modifier = Modifier.padding(vertical = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Default.Receipt, if (b.optBoolean("cancelled")) Muted else Green)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Bill #${b.optInt("no")}" + if (b.optBoolean("cancelled")) " (cancelled)" else "", fontWeight = FontWeight.SemiBold)
                    Text(b.optString("customer").takeIf { it.isNotBlank() && it != "null" } ?: if (b.optBoolean("on_credit")) "udhaar" else "cash",
                        color = Muted, fontSize = 13.sp)
                }
                Text(rupees(b.optDouble("total")), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun WeekBars(days: List<Pair<String, Double>>) {
    val max = (days.maxOfOrNull { it.second } ?: 0.0).coerceAtLeast(1.0)
    Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
        days.forEachIndexed { i, (day, v) ->
            val last = i == days.lastIndex
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                if (v > 0) Text(if (v >= 1000) "${inr.format(v / 1000)}k" else inr.format(v), fontSize = 10.sp, color = Muted)
                Canvas(Modifier.width(22.dp).height(100.dp)) {
                    val h = (size.height * (v / max)).toFloat().coerceAtLeast(4f)
                    drawRoundRect(Sand, cornerRadius = CornerRadius(8f, 8f))
                    drawRoundRect(if (last) Accent else Green, topLeft = Offset(0f, size.height - h), size = Size(size.width, h),
                        cornerRadius = CornerRadius(8f, 8f))
                }
                Spacer(Modifier.height(4.dp))
                Text(if (last) "Aaj" else day, fontSize = 11.sp, color = if (last) Accent else Muted,
                    fontWeight = if (last) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

// --- professor and student ------------------------------------------------------------------

@Composable
fun ProfessorHome(d: JSONObject) {
    val classes = d.optJSONArray("classes").objects()
    if (classes.isEmpty()) {
        InfoCard(Icons.Default.School, "Abhi koi class nahi", "Chat mein likho: “CSE-3 class banao”", null) {}
        return
    }
    val low = classes.sumOf { it.optJSONArray("low_attendance")?.length() ?: 0 }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatCard("Classes", "${classes.size}", Icons.Default.School, Green, Modifier.weight(1f))
        StatCard("Students", "${classes.sumOf { it.optInt("students") }}", Icons.Default.Groups, Green, Modifier.weight(1f))
        StatCard("75% se kam", "$low", Icons.Default.Warning, if (low > 0) Danger else Green, Modifier.weight(1f))
    }
    classes.forEach { c ->
        val att = if (c.isNull("attendance")) null else c.optDouble("attendance")
        Panel(c.optString("name")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ring(att)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${c.optInt("students")} students", fontWeight = FontWeight.SemiBold)
                    val lows = c.optJSONArray("low_attendance").objects()
                    Text(if (lows.isEmpty()) "Sabki attendance theek hai" else "Kam attendance: " + lows.joinToString { it.optString("name") },
                        color = if (lows.isEmpty()) Muted else Danger, fontSize = 13.sp)
                    c.optJSONArray("assessments").objects().lastOrNull()?.let {
                        Text("${it.optString("name")} average: ${it.optDouble("average_percent")}%", color = Muted, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun StudentHome(d: JSONObject) {
    val classes = d.optJSONArray("classes").objects()
    if (classes.isEmpty()) {
        InfoCard(Icons.Default.Groups, "Abhi koi class join nahi ki", "Chat mein likho: “join CSE-3”", null) {}
        return
    }
    classes.forEach { c ->
        val att = if (c.isNull("attendance")) null else c.optDouble("attendance")
        Panel("${c.optString("class")} · Roll ${c.optInt("roll")}") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ring(att)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${c.optInt("present")} / ${c.optInt("days")} din present", fontWeight = FontWeight.SemiBold)
                    if (att != null && att < 75) Text("Attendance 75% se kam hai", color = Danger, fontSize = 13.sp)
                    c.optJSONArray("marks").objects().forEach {
                        Text("${it.optString("name")}: ${inr.format(it.optDouble("score"))}/${inr.format(it.optDouble("out_of"))}",
                            color = Muted, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/** Attendance ring: green at 75% and above, red below. */
@Composable
fun Ring(percent: Double?) {
    val p = ((percent ?: 0.0) / 100).toFloat().coerceIn(0f, 1f)
    val color = when { percent == null -> Muted; percent >= 75 -> Green; else -> Danger }
    Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
            drawArc(Sand, -90f, 360f, false, style = stroke)
            drawArc(color, -90f, 360f * p, false, style = stroke)
        }
        Text(percent?.let { "${inr.format(it)}%" } ?: "–", fontWeight = FontWeight.Bold, color = color)
    }
}

// --- building blocks --------------------------------------------------------------------------

@Composable
fun SectionTitle(text: String) {
    Text(text, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Ink, modifier = Modifier.padding(top = 4.dp))
}

@Composable
fun Panel(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Paper).border(1.dp, Sand, RoundedCornerShape(20.dp))
        .padding(16.dp)) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink)
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
fun MiniStat(label: String, value: String, icon: ImageVector, tint: Color, modifier: Modifier) {
    Row(modifier.clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.08f)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, color = Muted, fontSize = 12.sp)
            Text(value, fontWeight = FontWeight.Bold, color = Ink)
        }
    }
}

@Composable
fun StatCard(label: String, value: String, icon: ImageVector, tint: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Paper).border(1.dp, Sand, RoundedCornerShape(18.dp)).padding(14.dp)) {
        Icon(icon, null, tint = tint)
        Spacer(Modifier.height(8.dp))
        Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Ink)
        Text(label, color = Muted, fontSize = 12.sp)
    }
}

@Composable
fun IconBadge(icon: ImageVector, tint: Color) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun PersonRow(name: String, amount: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(tint.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), color = tint, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Text(name, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Text(amount, fontWeight = FontWeight.Bold, color = tint)
    }
}

@Composable
fun ActionTile(a: QuickAction, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(Paper).border(1.dp, Sand, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick).padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Green.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(a.icon, null, tint = Green)
        }
        Spacer(Modifier.height(8.dp))
        Text(a.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun InfoCard(icon: ImageVector, title: String, body: String, button: String?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Paper).border(1.dp, Sand, RoundedCornerShape(22.dp))
        .padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = Muted, modifier = Modifier.size(36.dp))
        Text(title, fontWeight = FontWeight.Bold)
        if (body.isNotBlank()) Text(body, color = Muted, fontSize = 14.sp)
        button?.let { TextButton(onClick = onClick) { Text(it, color = Green) } }
    }
}
