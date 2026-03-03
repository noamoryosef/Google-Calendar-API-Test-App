package com.example.calenderapp

import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.example.calenderapp.ui.theme.CalenderAppTheme
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import android.util.Log
import com.google.android.gms.common.api.Scope
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import okhttp3.OkHttpClient
import okhttp3.Request
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import com.kizitonwose.calendar.compose.HorizontalCalendar
import com.kizitonwose.calendar.compose.rememberCalendarState
import com.kizitonwose.calendar.core.firstDayOfWeekFromLocale
import com.kizitonwose.calendar.core.daysOfWeek
import com.kizitonwose.calendar.core.CalendarDay
import com.kizitonwose.calendar.core.DayPosition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import com.kizitonwose.calendar.compose.HorizontalCalendar
import com.kizitonwose.calendar.compose.rememberCalendarState
import com.kizitonwose.calendar.core.firstDayOfWeekFromLocale
import com.kizitonwose.calendar.core.daysOfWeek
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Scaffold
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import java.time.format.DateTimeFormatter
import com.kizitonwose.calendar.core.yearMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.TimePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import java.time.LocalTime
import java.time.ZoneId


data class CalEvent(
    val title: String,
    val start: String
)
class MainActivity : ComponentActivity() {
    private lateinit var googleSignInClient: GoogleSignInClient
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestIdToken(getString(R.string.web_client_id))
            .requestScopes(Scope("https://www.googleapis.com/auth/calendar.events"))
            .build()

        googleSignInClient = GoogleSignIn.getClient(this, gso)
        enableEdgeToEdge()
        setContent {
            var selectedDate by remember { mutableStateOf(LocalDate.now()) }
            var events by remember { mutableStateOf(listOf<CalEvent>()) }
            val snackbarHostState = remember { SnackbarHostState() }
            var lastToken by remember { mutableStateOf<String?>(null) }
            var showAddDialog by remember { mutableStateOf(false) }
            var newTitle by remember { mutableStateOf("") }
            var newDate by remember { mutableStateOf(LocalDate.now()) }
            var newTime by remember { mutableStateOf(LocalTime.of(9, 0)) }
            val scope = rememberCoroutineScope()
            val eventDates = events.mapNotNull {
                try {
                    LocalDate.parse(it.start.substring(0, 10))
                } catch (e: Exception) {
                    null
                }
            }.toSet()
            val launcher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
                if (task.isSuccessful) {
                    val account = task.result
                    Log.d("SIGNIN", "Signed in as: ${account.email}")

                    scope.launch {
                        snackbarHostState.showSnackbar("Signed in as ${account.email}")
                    }

                    // Get Calendar access token (run off the UI thread)
                    Thread {
                        try {
                            val scope = "oauth2:https://www.googleapis.com/auth/calendar.events"
                            val token =
                                GoogleAuthUtil.getToken(this@MainActivity, account.account!!, scope)
                            Log.d("CAL_TOKEN", "Access token (first 25): ${token.take(25)}")
                            runOnUiThread { lastToken = token }
                            val client = OkHttpClient()

                            val timeMin = java.net.URLEncoder.encode(
                                java.time.Instant.now().toString(),
                                "UTF-8"
                            )

                            val url =
                                "https://www.googleapis.com/calendar/v3/calendars/primary/events" +
                                        "?maxResults=250" +
                                        "&singleEvents=true" +
                                        "&orderBy=startTime" +
                                        "&timeMin=$timeMin"

                            val request = Request.Builder()
                                .url(url)
                                .addHeader("Authorization", "Bearer $token")
                                .build()

                            client.newCall(request).execute().use { response ->
                                val body = response.body?.string()
                                Log.d("CAL_API", "HTTP ${response.code}")

                                if (response.isSuccessful && body != null) {

                                    val json = JSONObject(body)
                                    val items = json.getJSONArray("items")

                                    val list = mutableListOf<CalEvent>()

                                    for (i in 0 until items.length()) {
                                        val event = items.getJSONObject(i)
                                        val title = event.optString("summary", "No title")

                                        val startObj = event.optJSONObject("start")
                                        val startTime = startObj?.optString("dateTime")
                                            ?: startObj?.optString("date")
                                            ?: "No time"

                                        list.add(CalEvent(title, startTime))
                                    }

                                    runOnUiThread {
                                        events = list
                                    }

                                } else {
                                    runOnUiThread {
                                        events = listOf(
                                            CalEvent(
                                                title = "Error loading events",
                                                start = "HTTP ${response.code}"
                                            )
                                        )
                                    }
                                }
                            }
                        } catch (e: UserRecoverableAuthException) {
                            // If Google needs an extra user approval step
                            Log.e("CAL_TOKEN", "Needs user action", e)
                            startActivity(e.intent)
                        } catch (e: Exception) {
                            Log.e("CAL_TOKEN", "Token error", e)
                        }
                    }.start()
                } else {
                    Log.e("SIGNIN", "Sign-in failed", task.exception)
                }
            }

            val currentMonth = remember { YearMonth.now() }
            val calState = rememberCalendarState(
                startMonth = currentMonth.minusMonths(12),
                endMonth = currentMonth.plusMonths(12),
                firstVisibleMonth = currentMonth,
                firstDayOfWeek = firstDayOfWeekFromLocale(),
            )

            val monthTitleFormatter = remember { DateTimeFormatter.ofPattern("MMMM yyyy") }

            val filteredEvents = events.filter { e ->
                e.start.startsWith(selectedDate.toString())
            }

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) }
            ) { paddingValues ->

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                ) {

                    // Sign-in + Add button at top
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {

                            Button(onClick = {
                                launcher.launch(googleSignInClient.signInIntent)
                            }) {
                                Text("Sign in with Google")
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Button(
                                onClick = { showAddDialog = true },
                                enabled = lastToken != null
                            ) {
                                Text("Add event")
                            }

                            @OptIn(ExperimentalMaterial3Api::class)
                            if (showAddDialog) {
                                val datePickerState = rememberDatePickerState()

                                AlertDialog(
                                    onDismissRequest = { showAddDialog = false },
                                    title = { Text("Create event") },
                                    text = {
                                        Column {
                                            OutlinedTextField(
                                                value = newTitle,
                                                onValueChange = { newTitle = it },
                                                label = { Text("Event title") },
                                                modifier = Modifier.fillMaxWidth()
                                            )

                                            Spacer(Modifier.height(12.dp))

                                            Text("Date: $newDate")
                                            DatePicker(
                                                state = datePickerState,
                                                modifier = Modifier.fillMaxWidth()
                                            )

                                            Spacer(Modifier.height(12.dp))

                                            Text(
                                                "Time: %02d:%02d".format(
                                                    newTime.hour,
                                                    newTime.minute
                                                )
                                            )
                                            val timePickerState = rememberTimePickerState(
                                                initialHour = newTime.hour,
                                                initialMinute = newTime.minute
                                            )
                                            TimePicker(state = timePickerState)

                                            // Keep newTime in sync with picker
                                            newTime = LocalTime.of(
                                                timePickerState.hour,
                                                timePickerState.minute
                                            )
                                        }
                                    },
                                    confirmButton = {
                                        Button(onClick = {
                                            val token = lastToken ?: return@Button

                                            // Convert DatePicker millis -> LocalDate (if user picked a date)
                                            val millis = datePickerState.selectedDateMillis
                                            if (millis != null) {
                                                newDate = java.time.Instant.ofEpochMilli(millis)
                                                    .atZone(ZoneId.systemDefault())
                                                    .toLocalDate()
                                            }

                                            // Build start/end
                                            val start = newDate.atTime(newTime)
                                                .atZone(ZoneId.systemDefault())
                                            val end = start.plusMinutes(30)

                                            createEvent(
                                                token,
                                                newTitle.ifBlank { "Untitled event" },
                                                start,
                                                end
                                            )

                                            showAddDialog = false
                                            newTitle = ""
                                        }) {
                                            Text("Create")
                                        }
                                    },
                                    dismissButton = {
                                        Button(onClick = { showAddDialog = false }) {
                                            Text("Cancel")
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // Month header (e.g., March 2026) + navigation
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Button(onClick = {
                            scope.launch {
                                calState.animateScrollToMonth(calState.firstVisibleMonth.yearMonth.minusMonths(1))
                            }
                        }) { Text("<") }

                        Text(
                            text = calState.firstVisibleMonth.yearMonth.format(monthTitleFormatter),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )

                        Button(onClick = {
                            scope.launch {
                                calState.animateScrollToMonth(calState.firstVisibleMonth.yearMonth.plusMonths(1))
                            }
                        }) { Text(">") }
                    }

                    // Days of week row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        daysOfWeek().forEach { dow ->
                            Text(
                                text = dow.name.take(3),
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    val eventDates = events.mapNotNull {
                        try {
                            LocalDate.parse(it.start.substring(0, 10))
                        } catch (e: Exception) {
                            null
                        }
                    }.toSet()
                    // Calendar grid
                    HorizontalCalendar(
                        state = calState,
                        dayContent = { day ->
                            val isInMonth = day.position == DayPosition.MonthDate
                            val isSelected = day.date == selectedDate
                            val hasEvent = eventDates.contains(day.date)

                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(if (isSelected) Color(0xFFB39DDB) else Color.Transparent)
                                    .clickable(enabled = isInMonth) { selectedDate = day.date },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = day.date.dayOfMonth.toString(),
                                        color = if (isInMonth) Color.Black else Color.LightGray
                                    )

                                    if (hasEvent) {
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 4.dp)
                                                .size(6.dp)
                                                .background(Color(0xFF673AB7))
                                        )
                                    }
                                }
                            }
                        }
                    )

                    Text(
                        text = "Events for $selectedDate",
                        modifier = Modifier.padding(16.dp),
                        fontWeight = FontWeight.Bold
                    )

                    // Event cards for the selected date
                    LazyColumn(modifier = Modifier.padding(horizontal = 16.dp)) {
                        items(filteredEvents) { e ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                elevation = CardDefaults.cardElevation(4.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = e.title,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(text = e.start, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    // create event
    private fun createEvent(
        token: String,
        title: String,
        start: java.time.ZonedDateTime,
        end: java.time.ZonedDateTime
    ) {
        Thread {
            try {
                val client = OkHttpClient()

                val jsonBody = JSONObject().apply {
                    put("summary", title)
                    put("start", JSONObject().put("dateTime", start.toOffsetDateTime().toString()))
                    put("end", JSONObject().put("dateTime", end.toOffsetDateTime().toString()))
                }

                val mediaType = "application/json; charset=utf-8".toMediaType()
                val requestBody = jsonBody.toString().toRequestBody(mediaType)

                val request = Request.Builder()
                    .url("https://www.googleapis.com/calendar/v3/calendars/primary/events")
                    .addHeader("Authorization", "Bearer $token")
                    .post(requestBody)
                    .build()

                client.newCall(request).execute().use { response ->
                    Log.d("CAL_ADD", "HTTP ${response.code} ${response.body?.string()}")

                    // OPTIONAL: after creating, fetch events again (easy refresh)
                    // You can just click sign-in again for now; we’ll automate refresh next.
                }
            } catch (e: Exception) {
                Log.e("CAL_ADD", "Create event error", e)
            }
        }.start()
    }
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(
        text = "Hello $name!",
        modifier = modifier
    )
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    CalenderAppTheme {
        Greeting("Android")
    }
}