package com.ondevicellm.demo

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.ondevicellm.polish.EditHistory
import com.ondevicellm.polish.RuleRegistry
import com.ondevicellm.polish.SwipeAction
import java.io.File
import kotlin.concurrent.thread

class MainActivity : Activity() {

    private val rules = RuleRegistry()
    private val history = EditHistory()
    private val controller = PolishController(idleUnloadMs = 10_000)
    private lateinit var store: ModelStore

    private lateinit var field: PolishEditText
    private lateinit var status: TextView
    private lateinit var stats: TextView
    private lateinit var log: TextView
    private lateinit var models: Spinner
    private lateinit var gpu: CheckBox

    private var modelFiles: List<File> = emptyList()
    private var ruleId = rules.all.first().id
    private val prefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        applyInsets(findViewById(R.id.root))
        store = ModelStore(this)

        field = findViewById(R.id.field)
        status = findViewById(R.id.status)
        stats = findViewById(R.id.stats)
        log = findViewById(R.id.log)
        models = findViewById(R.id.models)
        gpu = findViewById(R.id.gpu)

        setUpStyles()
        gpu.isChecked = prefs.getBoolean("gpu", false)
        gpu.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean("gpu", checked).apply()
            configureBackend()
        }
        findViewById<Button>(R.id.importModel).setOnClickListener { pickModelFile() }
        field.onSwipe = ::onSwipe
        controller.onUnloaded = { if (!controller.busy) status.text = "Model unloaded (idle)" }

        refreshModels()
        installBundledModels()
        stats.text = "No polish yet.\nIdle memory: ${MemorySnapshot.read().format()}"
    }

    override fun onDestroy() {
        controller.shutdown()
        super.onDestroy()
    }

    private fun setUpStyles() {
        val group = findViewById<RadioGroup>(R.id.styles)
        ruleId = prefs.getString("rule", ruleId) ?: ruleId
        rules.all.forEach { rule ->
            val button = RadioButton(this).apply {
                id = View.generateViewId()
                text = rule.label
                tag = rule.id
            }
            group.addView(button)
            if (rule.id == ruleId) button.isChecked = true
        }
        group.setOnCheckedChangeListener { g, checkedId ->
            ruleId = g.findViewById<View>(checkedId).tag as String
            prefs.edit().putString("rule", ruleId).apply()
        }
    }

    private fun refreshModels() {
        modelFiles = store.list()
        val labels = if (modelFiles.isEmpty()) listOf("No model found") else
            modelFiles.map { "${it.name} (${it.length() / (1024 * 1024)} MB)" }
        models.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        // A new build default (polish.defaultModel) wins once; after that the user's pick is kept.
        val buildDefault = BuildConfig.DEFAULT_MODEL
        if (buildDefault.isNotEmpty() && prefs.getString("appliedDefault", null) != buildDefault &&
            modelFiles.any { it.name == buildDefault }
        ) {
            prefs.edit().putString("model", buildDefault).putString("appliedDefault", buildDefault).apply()
        }
        // Then the saved choice, then the model bundled in the APK, then the smallest file.
        val preferred = prefs.getString("model", null) ?: store.bundledNames().firstOrNull()
        models.setSelection(modelFiles.indexOfFirst { it.name == preferred }.coerceAtLeast(0))
        models.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                modelFiles.getOrNull(pos)?.let { prefs.edit().putString("model", it.name).apply() }
                configureBackend()
            }
            override fun onNothingSelected(p: AdapterView<*>?) = Unit
        }
        if (modelFiles.isEmpty()) {
            status.text = "No model. adb push a .litertlm file to\n${store.dir.absolutePath}\nor tap Import."
        }
    }

    /** First run only: copy the model bundled in the APK to storage so LiteRT-LM can map it. */
    private fun installBundledModels() {
        val missing = store.bundledNames().filterNot { name -> modelFiles.any { it.name == name } }
        if (missing.isEmpty()) return
        status.text = "Unpacking bundled model…"
        thread(name = "unpack") {
            val outcome = runCatching {
                store.installBundled { name, bytes ->
                    runOnUiThread { status.text = "Unpacking $name… ${bytes / (1024 * 1024)} MB" }
                }
            }
            runOnUiThread {
                outcome.onSuccess { refreshModels() }
                    .onFailure { status.text = "Unpacking failed: ${it.message}" }
            }
        }
    }

    private fun configureBackend() {
        val file = modelFiles.getOrNull(models.selectedItemPosition) ?: return
        val backendName = if (gpu.isChecked) "GPU" else "CPU"
        controller.configure(
            LiteRtLmBackend(file.absolutePath, gpu.isChecked, cacheDir.absolutePath),
            file.name,
            backendName,
        )
        status.text = "Ready: ${file.name} on $backendName (loads on first swipe)"
    }

    private fun onSwipe(action: SwipeAction) {
        when (action) {
            SwipeAction.POLISH -> polish()
            SwipeAction.UNDO -> {
                val restored = history.undo(field.text.toString())
                if (restored != null) {
                    setFieldText(restored)
                    status.text = "Undone"
                } else {
                    status.text = "Nothing to undo"
                }
            }
            SwipeAction.NONE -> Unit
        }
    }

    private fun polish() {
        if (!controller.isConfigured) {
            Toast.makeText(this, "Add a model first", Toast.LENGTH_SHORT).show()
            return
        }
        if (controller.busy) {
            status.text = "Still polishing the last swipe…"
            return
        }
        val text = field.text.toString()
        if (text.isBlank()) {
            status.text = "Type something first, then swipe right"
            return
        }
        val rule = rules.get(ruleId)
        status.text = if (controller.isLoaded) "Polishing (${rule.label})…"
            else "Loading model, then polishing (${rule.label})…"
        field.alpha = 0.6f
        controller.polish(text, rule) { report ->
            field.alpha = 1f
            val r = report.result
            when {
                report.error != null -> status.text = "Error: ${report.error.message}"
                r == null -> Unit
                // The user kept typing while we polished: don't overwrite their new text.
                field.text.toString() != text -> status.text = "Text changed while polishing, skipped"
                r.changed -> {
                    history.recordPolish(text, r.output)
                    setFieldText(r.output)
                    status.text = "Polished. Swipe left to undo."
                }
                r.rejectedReason != null -> status.text =
                    "Kept your text (${r.rejectedReason}).\nModel said: \"${r.rawModelOutput?.trim()?.substringBefore('\n')?.take(300)}\""
                else -> status.text = "Already fine, no changes"
            }
            showReport(report)
        }
    }

    private fun setFieldText(text: String) {
        field.setText(text)
        field.setSelection(text.length)
    }

    private fun showReport(report: PolishReport) {
        val r = report.result
        val before = report.before
        val after = report.after
        stats.text = buildString {
            appendLine("${getString(R.string.stats_title)}: ${report.modelName} / ${report.backendName}")
            if (r != null) {
                appendLine("style     ${r.ruleId}")
                appendLine("load      ${if (r.loadMs > 0) "${r.loadMs} ms" else "warm (already loaded)"}")
                appendLine("generate  ${r.generateMs} ms")
                appendLine("total     ${r.loadMs + r.generateMs} ms")
            }
            appendLine("before    ${before.format()}")
            appendLine("after     ${after.format()}")
            appendLine("Δ anon    ${(after.anonKb - before.anonKb).mb()}   (heap + KV cache)")
            appendLine("Δ file    ${(after.fileKb - before.fileKb).mb()}   (mapped model, evictable)")
            append(if (report.peakTracked) "peak RSS  ${after.peakKb.mb()} during this polish"
                   else "peak RSS  ${after.peakKb.mb()} since app start (reset not allowed)")
        }
        if (r != null) {
            val entry = buildString {
                appendLine("[${r.ruleId}] in:  ${r.input}")
                appendLine("       raw: ${r.rawModelOutput?.trim()?.substringBefore('\n')}")
                appendLine("       out: ${r.output}${r.rejectedReason?.let { "   (rejected: $it)" } ?: ""}")
            }
            log.text = (entry + "\n" + log.text).take(4000)
        }
    }

    private fun MemorySnapshot.format() =
        "rss ${rssKb.mb()} = anon ${anonKb.mb()} + file ${fileKb.mb()}"

    // ---- Model import (system file picker; no storage permission needed) ----

    private fun pickModelFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQUEST_IMPORT)
    }

    @Deprecated("Plain Activity keeps the demo dependency-free")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (requestCode != REQUEST_IMPORT || resultCode != RESULT_OK) return
        status.text = "Importing…"
        thread(name = "import") {
            val outcome = runCatching {
                store.import(uri) { bytes ->
                    runOnUiThread { status.text = "Importing… ${bytes / (1024 * 1024)} MB" }
                }
            }
            runOnUiThread {
                outcome.onSuccess {
                    prefs.edit().putString("model", it.name).apply()
                    refreshModels()
                }.onFailure { status.text = "Import failed: ${it.message}" }
            }
        }
    }

    private fun applyInsets(root: View) {
        // targetSdk 35 draws edge to edge; pad for the status bar, nav bar and keyboard.
        root.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                v.setPadding(i.left, i.top, i.right, i.bottom)
            }
            insets
        }
    }

    private companion object {
        const val REQUEST_IMPORT = 1
    }
}
