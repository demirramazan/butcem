package com.butcem.app.data

import org.json.JSONArray
import org.json.JSONObject

/** Web sürümüyle aynı JSON biçimi: web'den alınan yedek Android'e, Android'den alınan yedek web'e yüklenebilir. */
object BudgetJson {

    fun encode(d: BudgetData): String {
        val o = JSONObject()
        o.put("incomes", JSONArray(d.incomes.map { i ->
            JSONObject().apply {
                put("id", i.id); put("date", i.date); put("amount", i.amount); put("name", i.name)
                i.recurId?.let { put("recurId", it) }
            }
        }))
        o.put("expenses", JSONArray(d.expenses.map { e ->
            JSONObject().apply {
                put("id", e.id); put("date", e.date); put("amount", e.amount); put("cat", e.cat); put("note", e.note)
                e.recurId?.let { put("recurId", it) }
                e.card?.let { put("card", it) }
                e.inst?.let { i -> put("inst", JSONObject().apply { put("id", i.id); put("no", i.no); put("of", i.of); put("total", i.total) }) }
                e.receipt?.let { rc ->
                    put("receipt", JSONObject().apply {
                        rc.merchant?.let { put("merchant", it) }
                        put("items", JSONArray(rc.items.map { l -> JSONObject().apply { put("name", l.name); put("amount", l.amount) } }))
                        rc.vat?.let { put("vat", it) }
                        rc.pay?.let { put("pay", it) }
                    })
                }
            }
        }))
        o.put("limits", JSONObject().apply { d.limits.forEach { (k, v) -> put(k, v) } })
        o.put("recurring", JSONArray(d.recurring.map { r ->
            JSONObject().apply {
                put("id", r.id); put("type", r.type); put("name", r.name); put("amount", r.amount)
                put("cat", r.cat ?: JSONObject.NULL); put("day", r.day); put("since", r.since)
            }
        }))
        o.put("applied", JSONObject().apply { d.applied.forEach { put(it, true) } })
        o.put("reminders", JSONArray(d.reminders.map { r ->
            JSONObject().apply {
                put("id", r.id); put("kind", r.kind); put("title", r.title); put("person", r.person)
                put("amount", r.amount); put("asset", r.asset); put("due", r.due ?: ""); put("repeat", r.repeat)
                put("anchor", r.anchor ?: JSONObject.NULL); put("before", r.before); put("cat", r.cat ?: JSONObject.NULL)
                put("note", r.note); put("done", r.done); put("doneAt", r.doneAt ?: JSONObject.NULL); put("created", r.created ?: JSONObject.NULL)
                r.cardId?.let { put("cardId", it) }
                put("payments", JSONArray(r.payments.map { p ->
                    JSONObject().apply { put("date", p.date); put("amount", p.amount); put("due", p.due ?: JSONObject.NULL) }
                }))
            }
        }))
        o.put("goal", d.goal)
        o.put("theme", d.theme)
        o.put("city", d.city)
        o.put("carryOff", d.carryOff)
        o.put("carryFrom", d.carryFrom)
        o.put("cards", JSONArray(d.cards.map { c -> JSONObject().apply { put("id", c.id); put("name", c.name); put("cut", c.cut); put("due", c.due) } }))
        o.put("goldCal", JSONObject().apply {
            d.goldCal.forEach { (city, m) ->
                put(city, JSONObject().apply {
                    m.forEach { (code, c) ->
                        put(code, JSONObject().apply { c.buy?.let { put("buy", it) }; c.sell?.let { put("sell", it) }; c.date?.let { put("date", it) } })
                    }
                })
            }
        })
        return o.toString(1)
    }

    fun decode(text: String): BudgetData {
        val o = JSONObject(text)
        require(o.has("expenses") && o.has("incomes")) { "Geçersiz yedek" }

        fun JSONObject.str(n: String): String? = if (isNull(n)) null else optString(n)
        fun JSONArray?.objects(): List<JSONObject> =
            if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
        fun safe(v: Double) = if (v.isNaN() || v.isInfinite()) 0.0 else v

        val incomes = o.optJSONArray("incomes").objects().map {
            Income(it.getString("id"), it.getString("date"), it.getDouble("amount"), it.optString("name", "Gelir"), it.str("recurId"))
        }
        val expenses = o.optJSONArray("expenses").objects().map {
            val receipt = it.optJSONObject("receipt")?.let { r ->
                ReceiptDetail(
                    merchant = r.str("merchant"),
                    items = r.optJSONArray("items").objects().map { x -> ReceiptLine(x.optString("name"), safe(x.optDouble("amount", 0.0))) },
                    vat = if (r.has("vat") && !r.isNull("vat")) safe(r.getDouble("vat")) else null,
                    pay = r.str("pay"),
                )
            }
            val inst = it.optJSONObject("inst")?.let { i ->
                runCatching { Installment(i.getString("id"), i.getInt("no"), i.getInt("of"), safe(i.getDouble("total"))) }.getOrNull()
            }
            Expense(
                it.getString("id"), it.getString("date"), it.getDouble("amount"), it.str("cat") ?: "diger", it.str("note") ?: "", it.str("recurId"), receipt,
                card = it.str("card")?.takeIf { c -> c.isNotBlank() }, inst = inst,
            )
        }
        val recurring = o.optJSONArray("recurring").objects().map {
            Recurring(
                it.getString("id"), it.optString("type", "exp"), it.optString("name"), it.getDouble("amount"),
                it.str("cat"), it.optInt("day", 1).coerceIn(1, 31), it.optString("since", "2000-01"),
            )
        }
        val limits = o.optJSONObject("limits")?.let { l ->
            l.keys().asSequence().associateWith { safe(l.optDouble(it, 0.0)) }.filterValues { it > 0 }
        } ?: emptyMap()
        val applied = o.optJSONObject("applied")?.keys()?.asSequence()?.toSet() ?: emptySet()
        val reminders = o.optJSONArray("reminders").objects().mapNotNull {
            runCatching {
                Reminder(
                    id = it.getString("id"),
                    kind = it.optString("kind", "other"),
                    title = it.optString("title"),
                    person = it.str("person") ?: "",
                    amount = safe(it.optDouble("amount", 0.0)),
                    asset = it.str("asset")?.takeIf { a -> a.isNotBlank() } ?: "TRY",
                    due = it.str("due")?.takeIf { d -> d.isNotBlank() },
                    repeat = it.optString("repeat", "none"),
                    anchor = if (it.isNull("anchor")) null else it.optInt("anchor"),
                    before = it.optInt("before", 3),
                    cat = it.str("cat")?.takeIf { c -> c.isNotBlank() },
                    note = it.str("note") ?: "",
                    payments = it.optJSONArray("payments").objects().map { p ->
                        Payment(p.getString("date"), p.getDouble("amount"), p.str("due")?.takeIf { d -> d.isNotBlank() })
                    },
                    done = it.optBoolean("done", false),
                    doneAt = it.str("doneAt"),
                    created = it.str("created"),
                    cardId = it.str("cardId")?.takeIf { c -> c.isNotBlank() },
                )
            }.getOrNull()
        }

        return BudgetData(
            incomes = incomes,
            expenses = expenses,
            limits = limits,
            recurring = recurring,
            applied = applied,
            goal = safe(o.optDouble("goal", 0.0)),
            theme = o.optString("theme", "auto").takeIf { it in setOf("auto", "light", "dark") } ?: "auto",
            reminders = reminders,
            city = o.optString("city", ""),
            carryOff = o.optBoolean("carryOff", false),
            carryFrom = o.optString("carryFrom", ""),
            cards = o.optJSONArray("cards").objects().mapNotNull { c ->
                runCatching { Card(c.getString("id"), c.optString("name", "Kart"), c.optInt("cut", 1).coerceIn(1, 31), c.optInt("due", 10).coerceIn(1, 31)) }.getOrNull()
            },
            goldCal = o.optJSONObject("goldCal")?.let { gc ->
                gc.keys().asSequence().associateWith { city ->
                    val m = gc.optJSONObject(city) ?: JSONObject()
                    m.keys().asSequence().associateWith { code ->
                        val e = m.getJSONObject(code)
                        fun dbl(n: String) = if (e.has(n) && !e.isNull(n)) e.getDouble(n) else null
                        GoldCal(dbl("buy"), dbl("sell"), e.str("date"))
                    }
                }.filterValues { it.isNotEmpty() }
            } ?: emptyMap(),
        )
    }
}
