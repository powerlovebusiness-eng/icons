package x.icons

import android.app.*
import android.content.Intent
import android.content.pm.ResolveInfo
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.*
import android.os.Bundle
import android.text.*
import android.view.*
import android.widget.*
import java.io.File
import java.util.zip.*

data class S(var color: Int = -1, var tint: Int = 0, var alpha: Int = 100, var bright: Int = 100, var sat: Int = 100, var con: Int = 100) {
    fun str() = "$color,$tint,$alpha,$bright,$sat,$con"
    companion object { fun of(s: String) = s.split(",").map { it.toInt() }.let { S(it[0], it[1], it[2], it[3], it[4], it[5]) } }
    fun paint() = Paint(Paint.FILTER_BITMAP_FLAG).also { p ->
        val m = ColorMatrix().apply { setSaturation(sat / 100f) }
        val k = tint / 100f
        val l = floatArrayOf(.213f, .715f, .072f)
        val c = intArrayOf(Color.red(color), Color.green(color), Color.blue(color))
        val t = FloatArray(20); t[18] = 1f
        for (r in 0..2) {
            for (i in 0..2) t[r * 5 + i] = (if (r == i) 1 - k else 0f) + k * l[i] * c[r] / 255f * 1.5f
            t[r * 5 + 4] = k * c[r] * .15f
        }
        m.postConcat(ColorMatrix(t))
        val x = con / 100f; val b = bright / 100f * x; val o = 128 * (1 - x)
        m.postConcat(ColorMatrix(floatArrayOf(b,0f,0f,0f,o, 0f,b,0f,0f,o, 0f,0f,b,0f,o, 0f,0f,0f,alpha / 100f,0f)))
        p.colorFilter = ColorMatrixColorFilter(m)
    }
}

class M : Activity() {
    private val prefs by lazy { getSharedPreferences("s", 0) }
    private val apps by lazy {
        packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != packageName }.sortedBy { label(it).lowercase() }
    }
    private val cache = HashMap<String, Bitmap>()
    private val sel = LinkedHashSet<String>()
    private lateinit var root: LinearLayout
    private lateinit var body: LinearLayout
    private var draft = S()
    private val presets = linkedMapOf("Original" to S(), "Black" to S(Color.BLACK, 100), "White" to S(-1, 100, bright = 140),
        "Gray" to S(Color.GRAY, 100), "Transparent" to S(alpha = 0), "Frosted Glass" to S(-1, 70, 45),
        "Minimal" to S(alpha = 80, sat = 0, con = 80), "Monochrome" to S(sat = 0, con = 130))

    private fun label(r: ResolveInfo) = r.loadLabel(packageManager).toString()
    private fun key(r: ResolveInfo) = r.activityInfo.packageName + "/" + r.activityInfo.name
    private fun file(k: String) = File(filesDir, "i_" + k.replace(Regex("[^A-Za-z0-9]"), "_").lowercase())
    private fun style(k: String) = prefs.getString(k, null)?.let { S.of(it) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun source(r: ResolveInfo) = cache.getOrPut(key(r)) {
        val b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        val own = file(key(r))
        val d = if (own.exists()) BitmapDrawable(resources, own.path) else r.loadIcon(packageManager)
        d.setBounds(0, 0, 192, 192); d.draw(Canvas(b)); b
    }
    private fun render(r: ResolveInfo, s: S): Bitmap {
        val b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        Canvas(b).drawBitmap(source(r), 0f, 0f, s.paint()); return b
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        root = LinearLayout(this).apply { orientation = 1; fitsSystemWindows = true }
        body = LinearLayout(this).apply { orientation = 1; setPadding(dp(16), dp(12), dp(16), 0) }
        root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        val nav = LinearLayout(this)
        listOf("Home", "Icons", "Editor", "Presets", "Settings").forEachIndexed { i, n ->
            nav.addView(button(n) { show(i) }, LinearLayout.LayoutParams(0, dp(56), 1f))
        }
        root.addView(nav); setContentView(root); background(); show(0)
    }

    private fun background() {
        val f = File(filesDir, "bg")
        root.background = if (f.exists()) BitmapDrawable(resources, f.path) else ColorDrawable(Color.WHITE)
    }
    private fun card(c: Int = 0xEEFFFFFF.toInt()) = GradientDrawable().apply { setColor(c); cornerRadius = dp(14).toFloat(); setStroke(dp(1), 0xFFCCCCCC.toInt()) }
    private fun text(t: String, size: Float = 15f) = TextView(this).apply { text = t; textSize = size; setTextColor(Color.BLACK); setPadding(dp(4), dp(8), dp(4), dp(8)) }
    private fun button(t: String, f: () -> Unit) = text(t, 13f).apply { gravity = Gravity.CENTER; background = card(); setOnClickListener { f() } }
    private fun add(v: View) = body.addView(v, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    private fun show(tab: Int) {
        body.removeAllViews()
        when (tab) {
            0 -> {
                add(text("𝕴𝖈𝖔𝖓𝖘", 36f))
                add(text("Приложений: ${apps.size}\nИзменено: ${apps.count { style(key(it)) != null }}"))
                add(button("Выбрать иконки") { show(1) })
                add(button("Экспорт набора (icons.zip)") { create("application/zip", "icons.zip", 3) })
                add(text("Загрузите icons.zip в репозиторий, установите новый icon-pack.apk и выберите набор в настройках лаунчера (Nova, Lawnchair, Smart Launcher, Niagara, Apex, ADW). Стандартные лаунчеры Lenovo и Pixel сторонние наборы не поддерживают.", 13f))
            }
            1 -> library()
            2 -> editor()
            3 -> {
                val mine = prefs.getStringSet("presets", emptySet())!!.associate { it.substringBefore("=") to S.of(it.substringAfter("=")) }
                (presets + mine).forEach { (n, s) -> add(button(n) { draft = s.copy(); show(2) }) }
                add(button("+ Сохранить текущий (Custom)") {
                    val e = EditText(this)
                    AlertDialog.Builder(this).setTitle("Название").setView(e).setPositiveButton("OK") { _, _ ->
                        val set = prefs.getStringSet("presets", emptySet())!!.toMutableSet()
                        set.add(e.text.toString().replace("=", "") + "=" + draft.str())
                        prefs.edit().putStringSet("presets", set).apply(); show(3)
                    }.show()
                })
            }
            4 -> {
                add(button("Свой фон из галереи") { pick(1) })
                add(button("Белый фон") { File(filesDir, "bg").delete(); background() })
                add(button("Сбросить все иконки") {
                    AlertDialog.Builder(this).setMessage("Сбросить все изменения?").setNegativeButton("Нет", null).setPositiveButton("Да") { _, _ ->
                        apps.forEach { prefs.edit().remove(key(it)).apply(); file(key(it)).delete() }
                        cache.clear(); toast("Сброшено")
                    }.show()
                })
            }
        }
        body.alpha = 0f; body.animate().alpha(1f).setDuration(200).start()
    }

    private fun library() {
        var list = apps
        val search = EditText(this).apply { hint = "Поиск"; background = card(); setPadding(dp(12), dp(10), dp(12), dp(10)) }
        add(search)
        add(text("Нажмите, чтобы выбрать. Удерживайте, чтобы открыть одну.", 12f))
        val grid = GridView(this).apply { numColumns = GridView.AUTO_FIT; columnWidth = dp(84); verticalSpacing = dp(8); horizontalSpacing = dp(8) }
        val ad = object : BaseAdapter() {
            override fun getCount() = list.size
            override fun getItem(i: Int) = list[i]
            override fun getItemId(i: Int) = i.toLong()
            override fun getView(i: Int, old: View?, p: ViewGroup): View {
                val r = list[i]; val k = key(r)
                return text(label(r), 11f).apply {
                    gravity = Gravity.CENTER; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    background = card(if (k in sel) 0xFFBBBBBB.toInt() else 0xEEFFFFFF.toInt())
                    val d = BitmapDrawable(resources, render(r, style(k) ?: S())); d.setBounds(0, 0, dp(52), dp(52))
                    setCompoundDrawables(null, d, null, null)
                }
            }
        }
        grid.adapter = ad
        grid.setOnItemClickListener { _, _, i, _ -> val k = key(list[i]); if (!sel.remove(k)) sel.add(k); ad.notifyDataSetChanged() }
        grid.setOnItemLongClickListener { _, _, i, _ -> sel.clear(); sel.add(key(list[i])); draft = style(sel.first()) ?: S(); show(2); true }
        search.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(e: Editable) { list = apps.filter { label(it).contains(e, true) }; ad.notifyDataSetChanged() }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        body.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun targets() = if (sel.isEmpty()) apps else apps.filter { key(it) in sel }

    private fun editor() {
        val first = targets().firstOrNull() ?: return
        val img = ImageView(this)
        fun update() = img.setImageBitmap(render(first, draft))
        add(text(if (sel.isEmpty()) "Все приложения" else "Выбрано: ${sel.size} · ${label(first)}"))
        body.addView(img, LinearLayout.LayoutParams(-1, dp(160)))
        val scroll = ScrollView(this); val box = LinearLayout(this).apply { orientation = 1 }
        scroll.addView(box); body.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        fun slider(n: String, max: Int, v: Int, f: (Int) -> Unit) {
            box.addView(text(n, 12f))
            box.addView(SeekBar(this).apply {
                this.max = max; progress = v
                progressTintList = ColorStateList.valueOf(Color.BLACK); thumbTintList = progressTintList
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) { if (user) { f(p); update() } }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            })
        }
        val row = LinearLayout(this)
        listOf(Color.BLACK, Color.WHITE, Color.GRAY, Color.RED, 0xFFFF9800.toInt(), Color.YELLOW, Color.GREEN, Color.BLUE, 0xFF9C27B0.toInt()).forEach { c ->
            row.addView(View(this).apply { background = card(c); setOnClickListener { draft.color = c; draft.tint = 100; show(2) } }, LinearLayout.LayoutParams(0, dp(36), 1f))
        }
        box.addView(row)
        val hsv = FloatArray(3); Color.colorToHSV(draft.color, hsv)
        fun pickColor(i: Int, v: Float) { hsv[i] = v; draft.color = Color.HSVToColor(hsv); if (draft.tint == 0) draft.tint = 100 }
        slider("Цвет: оттенок", 360, hsv[0].toInt()) { pickColor(0, it.toFloat()) }
        slider("Цвет: насыщенность", 100, (hsv[1] * 100).toInt()) { pickColor(1, it / 100f) }
        slider("Цвет: светлота", 100, (hsv[2] * 100).toInt()) { pickColor(2, it / 100f) }
        slider("Сила окраски", 100, draft.tint) { draft.tint = it }
        slider("Непрозрачность (0 = невидимая)", 100, draft.alpha) { draft.alpha = it }
        slider("Яркость", 200, draft.bright) { draft.bright = it }
        slider("Насыщенность", 200, draft.sat) { draft.sat = it }
        slider("Контраст", 200, draft.con) { draft.con = it }
        if (sel.size == 1) {
            box.addView(button("Своя картинка из галереи") { pick(2) })
            box.addView(button("Экспорт PNG") { create("image/png", "icon.png", 4) })
        }
        val actions = LinearLayout(this)
        actions.addView(button("Сброс") { draft = S(); targets().forEach { prefs.edit().remove(key(it)).apply(); file(key(it)).delete(); cache.remove(key(it)) }; show(2) }, LinearLayout.LayoutParams(0, dp(48), 1f))
        actions.addView(button("Сохранить") { val e = prefs.edit(); targets().forEach { e.putString(key(it), draft.str()) }; e.apply(); toast("Сохранено. Обновите набор на главной.") }, LinearLayout.LayoutParams(0, dp(48), 1f))
        body.addView(actions); update()
    }

    private fun pick(code: Int) = startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), code)
    private fun create(type: String, name: String, code: Int) = startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type).putExtra(Intent.EXTRA_TITLE, name), code)

    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (result != RESULT_OK) return
        try {
            when (code) {
                1 -> { contentResolver.openInputStream(uri)!!.use { i -> File(filesDir, "bg").outputStream().use { i.copyTo(it) } }; background() }
                2 -> { val k = sel.first(); contentResolver.openInputStream(uri)!!.use { i -> file(k).outputStream().use { i.copyTo(it) } }; cache.remove(k); show(2) }
                3 -> export(ZipOutputStream(contentResolver.openOutputStream(uri, "wt")))
                4 -> contentResolver.openOutputStream(uri, "wt")!!.use { render(targets().first(), draft).compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        } catch (e: Exception) { toast("Ошибка: ${e.message}") }
    }

    private fun export(zip: ZipOutputStream) = zip.use { z ->
        val filter = StringBuilder("<resources>\n")
        val list = StringBuilder("<resources>\n")
        var n = 0
        apps.forEach { r ->
            val s = style(key(r)) ?: if (file(key(r)).exists()) S() else return@forEach
            val name = file(key(r)).name
            z.putNextEntry(ZipEntry("res/drawable-nodpi/$name.png")); render(r, s).compress(Bitmap.CompressFormat.PNG, 100, z)
            filter.append("<item component=\"ComponentInfo{${key(r)}}\" drawable=\"$name\"/>\n")
            list.append("<item drawable=\"$name\"/>\n"); n++
        }
        filter.append("</resources>"); list.append("</resources>")
        mapOf("res/xml/appfilter.xml" to filter, "assets/appfilter.xml" to filter, "res/xml/drawable.xml" to list).forEach { (p, t) ->
            z.putNextEntry(ZipEntry(p)); z.write(t.toString().toByteArray())
        }
        toast("Экспортировано иконок: $n")
    }
}
