package com.example.register

import android.content.ContentValues
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.*

class FineActivity : BaseActivity() {

    private lateinit var dbHelper: DatabaseHelper
    private lateinit var rvFineList: RecyclerView
    private lateinit var tvTotal: TextView
    private lateinit var tvPaid: TextView
    private lateinit var tvRemaining: TextView
    private val fineRecords = mutableListOf<StudentFineRecord>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_fine)

        dbHelper = DatabaseHelper(this)

        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        tvTotal = findViewById(R.id.tvTotalFine)
        tvPaid = findViewById(R.id.tvPaidFine)
        tvRemaining = findViewById(R.id.tvRemainingFine)
        rvFineList = findViewById(R.id.rvFineList)
        rvFineList.layoutManager = LinearLayoutManager(this)

        loadFineData()
    }

    private fun loadFineData() {
        fineRecords.clear()
        val db = dbHelper.readableDatabase
        
        // Query to get total fine and total paid per student
        val query = """
            SELECT s.id, s.roll_no, s.name,
            (SELECT SUM(fine) FROM attendance WHERE student_id = s.id) as total_fine,
            (SELECT SUM(amount) FROM payments WHERE student_id = s.id) as total_paid
            FROM students s
            GROUP BY s.id
            HAVING total_fine > 0 OR total_paid > 0
            ORDER BY CAST(s.roll_no AS INTEGER) ASC
        """
        
        val cursor = db.rawQuery(query, null)
        var grandTotal = 0.0
        var grandPaid = 0.0

        while (cursor.moveToNext()) {
            val id = cursor.getInt(0)
            val roll = cursor.getString(1) ?: ""
            val name = cursor.getString(2) ?: ""
            val totalFine = cursor.getDouble(3)
            val totalPaid = cursor.getDouble(4)
            
            fineRecords.add(StudentFineRecord(id, roll, name, totalFine, totalPaid))
            grandTotal += totalFine
            grandPaid += totalPaid
        }
        cursor.close()

        tvTotal.text = "Total Fine: Rs. ${grandTotal.toInt()}"
        tvPaid.text = "Paid: Rs. ${grandPaid.toInt()}"
        tvRemaining.text = "Remaining: Rs. ${(grandTotal - grandPaid).toInt()}"

        rvFineList.adapter = FineAdapter(fineRecords) { record ->
            showPaymentDialog(record)
        }
    }

    private fun showPaymentDialog(record: StudentFineRecord) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_record_payment, null)
        val etAmount = view.findViewById<EditText>(R.id.etAmount)
        val etNote = view.findViewById<EditText>(R.id.etNote)
        
        val remaining = record.totalFine - record.totalPaid
        etAmount.setText(remaining.toInt().toString())

        AlertDialog.Builder(this)
            .setTitle("Record Payment - ${record.name}")
            .setView(view)
            .setPositiveButton("Save") { _, _ ->
                val amountStr = etAmount.text.toString()
                if (amountStr.isNotEmpty()) {
                    val amount = amountStr.toDouble()
                    val note = etNote.text.toString()
                    savePayment(record.id, amount, note)
                    loadFineData()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun savePayment(studentId: Int, amount: Double, note: String) {
        val db = dbHelper.writableDatabase
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val values = ContentValues().apply {
            put("student_id", studentId)
            put("amount", amount)
            put("date", date)
            put("note", note)
        }
        db.insert("payments", null, values)
        Toast.makeText(this, "Payment recorded", Toast.LENGTH_SHORT).show()
    }

    data class StudentFineRecord(
        val id: Int,
        val rollNo: String,
        val name: String,
        val totalFine: Double,
        val totalPaid: Double
    )

    class FineAdapter(
        private val items: List<StudentFineRecord>,
        private val onItemClick: (StudentFineRecord) -> Unit
    ) : RecyclerView.Adapter<FineAdapter.ViewHolder>() {

        class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val tvRoll = v.findViewById<TextView>(R.id.tvRoll)
            val tvName = v.findViewById<TextView>(R.id.tvName)
            val tvFine = v.findViewById<TextView>(R.id.tvFine)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_fine_row, parent, false)
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            holder.tvRoll.text = item.rollNo
            holder.tvName.text = item.name
            val remaining = item.totalFine - item.totalPaid
            holder.tvFine.text = "Rs. ${remaining.toInt()}"
            
            if (remaining <= 0) {
                holder.tvFine.setTextColor(ContextCompat.getColor(holder.itemView.context, R.color.status_present))
                holder.tvFine.text = "Cleared"
            } else {
                holder.tvFine.setTextColor(ContextCompat.getColor(holder.itemView.context, R.color.status_absent))
            }

            holder.itemView.setOnClickListener { onItemClick(item) }
        }

        override fun getItemCount() = items.size
    }
}
