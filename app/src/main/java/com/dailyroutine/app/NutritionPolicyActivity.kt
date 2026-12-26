package com.dailyroutine.app

import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NutritionPolicyActivity : AppCompatActivity() {

    private var exportInProgress = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_nutrition_policy)

        InsetHelper.applyTopPadding(findViewById(R.id.appBar))
        InsetHelper.applyBottomMargin(findViewById(R.id.cardAcknowledge))

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.navigationIcon?.setTint(ContextCompat.getColor(this, R.color.textPrimary))
        toolbar.setNavigationOnClickListener { finish() }

        setupAcknowledgmentSection()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, 101, 0, "Download Policy").apply {
            setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
            icon = ContextCompat.getDrawable(this@NutritionPolicyActivity, R.drawable.ic_pdf)?.mutate()?.apply {
                setTint(ContextCompat.getColor(this@NutritionPolicyActivity, R.color.textPrimary))
            }
        }
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == 101) {
            handlePdfDownload()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun handlePdfDownload() {
        if (exportInProgress) return
        exportInProgress = true
        Toast.makeText(this, "Generating PDF…", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val pdfFile = withContext(Dispatchers.IO) {
                NutritionPdfExporter.generatePdf(applicationContext)
            }
            exportInProgress = false
            if (isFinishing || isDestroyed) return@launch
            if (pdfFile != null && pdfFile.exists()) {
                val root = findViewById<View>(android.R.id.content)
                Snackbar.make(root, "PDF downloaded to Downloads folder", Snackbar.LENGTH_LONG)
                    .setAction("Open") {
                        try {
                            val uri: Uri = FileProvider.getUriForFile(
                                this@NutritionPolicyActivity,
                                "$packageName.fileprovider",
                                pdfFile
                            )
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, "application/pdf")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            startActivity(Intent.createChooser(intent, "Open Fair Use Policy PDF"))
                        } catch (_: Exception) {
                            Toast.makeText(this@NutritionPolicyActivity, "Downloaded: ${pdfFile.name}", Toast.LENGTH_LONG).show()
                        }
                    }.show()
            } else {
                Toast.makeText(this@NutritionPolicyActivity, "Failed to generate PDF. Please try again.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupAcknowledgmentSection() {
        val cbAck = findViewById<CheckBox>(R.id.cbAcknowledgePolicy)
        val btnAck = findViewById<Button>(R.id.btnAcknowledgePolicy)
        val tvStatusDate = findViewById<TextView>(R.id.tvAckDateStatus)

        val isAlreadyAck = UserSettingsStore.hasAcknowledgedNutritionPolicy(this)
        val ackDate = UserSettingsStore.getNutritionPolicyAcknowledgedDate(this)
        val states = arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf(android.R.attr.state_enabled))
        btnAck.backgroundTintList = ColorStateList(
            states,
            intArrayOf(
                ContextCompat.getColor(this, R.color.cardStroke),
                ContextCompat.getColor(this, R.color.nutritionHeaderBg)
            )
        )
        btnAck.setTextColor(
            ColorStateList(
                states,
                intArrayOf(
                    ContextCompat.getColor(this, R.color.textSecondary),
                    ContextCompat.getColor(this, android.R.color.white)
                )
            )
        )

        if (isAlreadyAck) {
            cbAck.isChecked = true
            cbAck.isEnabled = false
            btnAck.visibility = View.GONE
            tvStatusDate.visibility = View.VISIBLE
            tvStatusDate.text = "✓ Acknowledged on ${ackDate ?: "record"}"
        } else {
            btnAck.isEnabled = cbAck.isChecked
            cbAck.setOnCheckedChangeListener { _, isChecked ->
                btnAck.isEnabled = isChecked
            }
            btnAck.setOnClickListener {
                val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                UserSettingsStore.setNutritionPolicyAcknowledged(this, dateStr)

                cbAck.isChecked = true
                cbAck.isEnabled = false
                btnAck.visibility = View.GONE
                tvStatusDate.visibility = View.VISIBLE
                tvStatusDate.text = "✓ Acknowledged on $dateStr"

                Toast.makeText(this, "Nutrition Fair Use Policy Acknowledged!", Toast.LENGTH_LONG).show()
            }
        }
    }
}
