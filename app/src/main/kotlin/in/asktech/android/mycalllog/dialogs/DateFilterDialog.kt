package `in`.asktech.android.mycalllog.dialogs

import android.app.DatePickerDialog
import android.view.View
import org.fossify.commons.activities.BaseSimpleActivity
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.commons.extensions.viewBinding
import org.fossify.phone.R
import org.fossify.phone.databinding.DialogDateFilterBinding
import org.fossify.phone.extensions.config
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class DateFilterDialog(
    val activity: BaseSimpleActivity,
    private val callback: () -> Unit
) {
    private val binding by activity.viewBinding(DialogDateFilterBinding::inflate)
    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    private var fromDate: Long = activity.config.callLogFilterFromDate
    private var toDate: Long = activity.config.callLogFilterToDate

    init {
        updateDateLabels()

        binding.dateFilterFromValue.setOnClickListener {
            showDatePicker(fromDate, isEndOfDay = false) { selected ->
                fromDate = selected
                updateDateLabels()
            }
        }

        binding.dateFilterToValue.setOnClickListener {
            showDatePicker(toDate, isEndOfDay = true) { selected ->
                toDate = selected
                updateDateLabels()
            }
        }

        activity.getAlertDialogBuilder()
            .setPositiveButton(R.string.apply) { _, _ ->
                activity.config.callLogFilterFromDate = fromDate
                activity.config.callLogFilterToDate = toDate
                callback()
            }
            .setNeutralButton(R.string.clear_dates) { _, _ ->
                fromDate = 0L
                toDate = 0L
                activity.config.callLogFilterFromDate = 0L
                activity.config.callLogFilterToDate = 0L
                updateDateLabels()
                callback()
            }
            .setNegativeButton(org.fossify.commons.R.string.cancel, null)
            .apply {
                activity.setupDialogStuff(binding.root, this, R.string.date_filter)
            }
    }

    private fun updateDateLabels() {
        binding.dateFilterFromValue.text = if (fromDate > 0L) {
            dateFormat.format(fromDate)
        } else {
            activity.getString(R.string.select_date)
        }

        binding.dateFilterToValue.text = if (toDate > 0L) {
            dateFormat.format(toDate)
        } else {
            activity.getString(R.string.select_date)
        }
    }

    private fun showDatePicker(initialMillis: Long, isEndOfDay: Boolean, onDateSelected: (Long) -> Unit) {
        val calendar = Calendar.getInstance()
        if (initialMillis > 0L) {
            calendar.timeInMillis = initialMillis
        }

        val datePickerDialog = DatePickerDialog(
            activity,
            null,
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        )

        var isShown = false
        datePickerDialog.setOnShowListener {
            datePickerDialog.getButton(DatePickerDialog.BUTTON_POSITIVE)?.visibility = View.GONE
            isShown = true
        }

        datePickerDialog.datePicker.setOnDateChangedListener { _, year, month, dayOfMonth ->
            if (!isShown) return@setOnDateChangedListener

            val selected = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, dayOfMonth)
                if (isEndOfDay) {
                    set(Calendar.HOUR_OF_DAY, 23)
                    set(Calendar.MINUTE, 59)
                    set(Calendar.SECOND, 59)
                    set(Calendar.MILLISECOND, 999)
                } else {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
            }
            onDateSelected(selected.timeInMillis)
            datePickerDialog.dismiss()
        }

        datePickerDialog.show()
    }
}
