import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.io.FileInputStream
import java.util.Properties


val props = Properties()
props.load(FileInputStream("config.properties"))
val BOT_TOKEN = props.getProperty("bot.token") ?: error("Создайте config.properties с bot.token=...")

fun sendMessage(chatId: String, text: String) {
    val urlString = "https://api.telegram.org/bot$BOT_TOKEN/sendMessage" +
            "?chat_id=$chatId&text=${URLEncoder.encode(text, "UTF-8")}"
    val url = URL(urlString)
    with(url.openConnection() as HttpURLConnection) {
        requestMethod = "GET"
        inputStream.bufferedReader().use { it.readText() }
    }
}

fun getUpdates(offset: Long): String {
    val urlString = "https://api.telegram.org/bot$BOT_TOKEN/getUpdates?timeout=100&offset=$offset"
    val url = URL(urlString)
    return with(url.openConnection() as HttpURLConnection) {
        requestMethod = "GET"
        inputStream.bufferedReader().use { it.readText() }
    }
}

data class Message(val updateId: Long, val chatId: String, val text: String)

fun parseMessages(json: String): List<Message> {
    val results = mutableListOf<Message>()
    val regex = Regex(
        """"update_id":(\d+).*?"chat":\{"id":(\d+).*?"text":"(.*?)(?<!\\)"""",
        RegexOption.DOT_MATCHES_ALL
    )
    regex.findAll(json).forEach { match ->
        if (match.groupValues.size >= 4) {
            val updateId = match.groupValues[1].toLong()
            val chatId = match.groupValues[2]
            val text = match.groupValues[3]
            results.add(Message(updateId, chatId, text))
        }
    }
    return results
}

fun sendQuizResult(chatId: String, correct: Int, total: Int) {
    val resultText = "Квиз завершён! Ваш результат: $correct из $total правильных ответов.\nСпасибо за участие!"
    sendMessage(chatId, resultText)
}

fun main() {
    var lastUpdateId = 0L
    val questions = listOf(
        "Какое животное обитает только в Китае?\n1.Коала\n2.Верблюд\n3.Панда\n4.Слон",
        "Какой редкий дельфин встречается только в реке Янцзы?\n1.Белый дельфин\n2.Косатка\n3.Белуха\n4.Амурский осётр",
        "Какой вид обезьяны является эндемиком Китая?\n1.Горилла\n2.Золотистая обезьяна\n3.Гиббон\n4.Макак-резус",
        "Какой крупный хищник, находящийся под угрозой исчезновения, обитает только в Китае?\n1.Амурский тигр\n2.Южно-китайский тигр\n3.Лев\n4.Ягуар",
        "Какую птицу, считающуюся символом долголетия, можно встретить только в Китае?\n1.Маньчжурский журавль\n2.Фламинго\n3.Лебедь-кликун\n4.Серый журавль"
    )
    val answers = listOf("3", "1", "2", "2", "1")
    val userStates = mutableMapOf<String, Int>()
    val userScores = mutableMapOf<String, Int>()

    println("Бот запущен...")

    while (true) {
        try {
            val response = getUpdates(lastUpdateId + 1)
            val messages = parseMessages(response)
            for (msg in messages) {
                lastUpdateId = msg.updateId
                val chatId = msg.chatId
                val text = msg.text.trim()
                val questionIndex = userStates.getOrDefault(chatId, 0)

                if (text == "/start") {
                    sendMessage(chatId, "Привет! Начнём квиз.\n${questions[0]}")
                    userStates[chatId] = 0
                    userScores[chatId] = 0
                } else if (questionIndex < questions.size) {
                    if (text == answers[questionIndex]) {
                        sendMessage(chatId, "✅ Верно!")
                        userScores[chatId] = userScores.getOrDefault(chatId, 0) + 1
                        val nextIndex = questionIndex + 1
                        if (nextIndex < questions.size) {
                            sendMessage(chatId, questions[nextIndex])
                            userStates[chatId] = nextIndex
                        } else {
                            val score = userScores[chatId] ?: 0
                            sendQuizResult(chatId, score, questions.size)
                            userStates.remove(chatId)
                            userScores.remove(chatId)
                        }
                    } else if (text in listOf("1", "2", "3", "4")) {
                        sendMessage(chatId, "❌ Неверно. Попробуйте ещё раз.")
                    } else {
                        sendMessage(chatId, "Пожалуйста, ответьте цифрой от 1 до 4 или введите /start")
                    }
                } else {
                    sendMessage(chatId, "Введите /start для начала квиза.")
                }
            }
        } catch (e: Exception) {
            println("Ошибка: ${e.message}")
            Thread.sleep(3000)
        }
        Thread.sleep(1000)
    }
}
