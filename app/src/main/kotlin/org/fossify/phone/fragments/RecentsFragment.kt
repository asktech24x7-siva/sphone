package org.fossify.phone.fragments

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.provider.CallLog.Calls
import android.util.AttributeSet
import android.widget.PopupMenu
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.fossify.commons.extensions.adjustAlpha
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.baseConfig
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.beGoneIf
import org.fossify.commons.extensions.beVisible
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getContrastColor
import org.fossify.commons.extensions.getMyContactsCursor
import org.fossify.commons.extensions.hasPermission
import org.fossify.commons.extensions.isVisible
import org.fossify.commons.extensions.normalizePhoneNumber
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.underlineText
import org.fossify.commons.helpers.ContactsHelper
import org.fossify.commons.helpers.MyContactsContentProvider
import org.fossify.commons.helpers.PERMISSION_READ_CALL_LOG
import org.fossify.commons.helpers.SMT_PRIVATE
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.models.contacts.Contact
import org.fossify.phone.R
import org.fossify.phone.activities.MainActivity
import org.fossify.phone.activities.SimpleActivity
import org.fossify.phone.adapters.RecentCallsAdapter
import org.fossify.phone.databinding.FragmentRecentsBinding
import org.fossify.phone.extensions.areMultipleSIMsAvailable
import org.fossify.phone.extensions.config
import org.fossify.phone.extensions.runAfterAnimations
import org.fossify.phone.extensions.startAddContactIntent
import org.fossify.phone.extensions.startCallWithConfirmationCheck
import org.fossify.phone.extensions.startContactDetailsIntent
import org.fossify.phone.helpers.RecentsHelper
import org.fossify.phone.interfaces.RefreshItemsListener
import org.fossify.phone.models.CallLogItem
import org.fossify.phone.models.RecentCall

class RecentsFragment(
    context: Context, attributeSet: AttributeSet,
) : MyViewPagerFragment<MyViewPagerFragment.RecentsInnerBinding>(context, attributeSet), RefreshItemsListener {

    private lateinit var binding: FragmentRecentsBinding
    private var allRecentCalls = listOf<CallLogItem>()
    private var recentsAdapter: RecentCallsAdapter? = null

    private var searchQuery: String? = null
    private var recentsHelper = RecentsHelper(context)
    private var selectedCallTypeFilter = FILTER_ALL
    private var selectedSimFilter = SIM_FILTER_ALL
    private var filterTextColor = 0
    private var filterProperPrimaryColor = 0
    private var cachedFilteredCalls = listOf<RecentCall>()
    private var displayedCallLimit = INITIAL_DISPLAY_LIMIT
    private var isInitialLoad = true

    companion object {
        private const val INITIAL_DISPLAY_LIMIT = 20
        private const val PAGE_SIZE = 20

        private const val FILTER_ALL = 0
        private const val FILTER_MISSED = 1
        private const val FILTER_INCOMING = 2
        private const val FILTER_OUTGOING = 3
        private const val FILTER_REJECTED = 4
        private const val FILTER_UNSAVED = 5

        private const val SIM_FILTER_ALL = 0
        private val COLOR_MISSED = Color.parseColor("#E53935")
        private val COLOR_INCOMING = Color.parseColor("#43A047")
        private val COLOR_OUTGOING = Color.parseColor("#1E88E5")
        private val COLOR_REJECTED = Color.parseColor("#FB8C00")
        private val COLOR_UNSAVED = Color.parseColor("#8E24AA")
    }

    override fun onFinishInflate() {
        super.onFinishInflate()
        binding = FragmentRecentsBinding.bind(this)
        innerBinding = RecentsInnerBinding(binding)
    }

    override fun setupFragment() {
        val placeholderResId = if (context.hasPermission(PERMISSION_READ_CALL_LOG)) {
            R.string.no_previous_calls
        } else {
            R.string.could_not_access_the_call_history
        }

        binding.recentsPlaceholder.text = context.getString(placeholderResId)
        binding.recentsPlaceholder2.apply {
            underlineText()
            setOnClickListener {
                requestCallLogPermission()
            }
        }

        setupFilterBar()
    }

    private fun setupFilterBar() {
        if (context.config.rememberCallLogFilters) {
            selectedCallTypeFilter = context.config.selectedCallTypeFilter
            selectedSimFilter = context.config.selectedSimFilter
        }

        binding.recentsSimFilterIcon.apply {
            beVisibleIf(context.areMultipleSIMsAvailable())
            setOnClickListener { view ->
                PopupMenu(context, view).apply {
                    menu.add(0, 0, 0, context.getString(R.string.filter_all))
                    menu.add(0, 1, 1, context.getString(R.string.sim_1))
                    menu.add(0, 2, 2, context.getString(R.string.sim_2))
                    setOnMenuItemClickListener { item ->
                        selectedSimFilter = item.itemId
                        if (context.config.rememberCallLogFilters) {
                            context.config.selectedSimFilter = selectedSimFilter
                        }
                        updateSimIconColor()
                        context.toast(item.title.toString())
                        applyCurrentFilters()
                        true
                    }
                    show()
                }
            }
            setOnLongClickListener {
                if (selectedSimFilter != SIM_FILTER_ALL) {
                    selectedSimFilter = SIM_FILTER_ALL
                    if (context.config.rememberCallLogFilters) {
                        context.config.selectedSimFilter = selectedSimFilter
                    }
                    updateSimIconColor()
                    context.toast(context.getString(R.string.filter_all))
                    applyCurrentFilters()
                    true
                } else {
                    false
                }
            }
        }

        val tabs = listOf(
            binding.filterTabAll to FILTER_ALL,
            binding.filterTabMissed to FILTER_MISSED,
            binding.filterTabIncoming to FILTER_INCOMING,
            binding.filterTabOutgoing to FILTER_OUTGOING,
            binding.filterTabRejected to FILTER_REJECTED,
            binding.filterTabUnsaved to FILTER_UNSAVED
        )
        tabs.forEach { (tab, filter) ->
            tab.setOnClickListener {
                selectedCallTypeFilter = filter
                if (context.config.rememberCallLogFilters) {
                    context.config.selectedCallTypeFilter = selectedCallTypeFilter
                }
                updateFilterTabStyles()
                applyCurrentFilters()
            }
        }

        binding.recentsClearFilters.setOnClickListener {
            selectedCallTypeFilter = FILTER_ALL
            selectedSimFilter = SIM_FILTER_ALL
            context.config.callLogFilterFromDate = 0L
            context.config.callLogFilterToDate = 0L
            if (context.config.rememberCallLogFilters) {
                context.config.selectedCallTypeFilter = FILTER_ALL
                context.config.selectedSimFilter = SIM_FILTER_ALL
            }
            updateSimIconColor()
            updateFilterTabStyles()
            applyCurrentFilters()
        }

        binding.recentsList.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dy <= 0) return
                val layoutManager = recyclerView.layoutManager as? LinearLayoutManager ?: return
                val lastVisible = layoutManager.findLastVisibleItemPosition()
                val totalItems = layoutManager.itemCount
                if (displayedCallLimit < cachedFilteredCalls.size && lastVisible >= totalItems - 5) {
                    displayedCallLimit += PAGE_SIZE
                    val nextSlice = groupCallsByDate(cachedFilteredCalls.take(displayedCallLimit))
                    gotRecents(nextSlice)
                }
            }
        })
    }

    private fun updateSimIconColor() {
        if (filterTextColor == 0) return
        val color = if (selectedSimFilter != SIM_FILTER_ALL) COLOR_MISSED else filterTextColor
        binding.recentsSimFilterIcon.applyColorFilter(color)
    }

    fun applyDateFilter() {
        applyCurrentFilters()
    }

    private fun applyCurrentFilters(resetLimit: Boolean = true) {
        if (resetLimit) {
            displayedCallLimit = INITIAL_DISPLAY_LIMIT
        }

        ensureBackgroundThread {
            val rawCalls = allRecentCalls
                .filterIsInstance<RecentCall>()
                .flatMap { it.groupedCalls ?: listOf(it) }
                .distinctBy { it.id }
                .sortedByDescending { it.startTS }

            val query = searchQuery?.trim()?.replace("\\s+".toRegex(), " ").orEmpty()
            val searched = if (query.isNotEmpty()) {
                rawCalls.filter { it.name.contains(query, true) || it.doesContainPhoneNumber(query) }
            } else {
                rawCalls
            }

            val filtered = filterAndGroupCalls(searched)
            cachedFilteredCalls = filtered
            val groupedByDate = groupCallsByDate(filtered.take(displayedCallLimit))
            activity?.runOnUiThread {
                gotRecents(groupedByDate)
            }
        }
    }

    private fun filterAndGroupCalls(calls: List<RecentCall>): List<RecentCall> {
        val fromDate = context.config.callLogFilterFromDate
        val toDate = context.config.callLogFilterToDate

        val dateAndSimFiltered = calls.filter { call ->
            val matchesFrom = fromDate <= 0L || call.startTS >= fromDate
            val matchesTo = toDate <= 0L || call.startTS <= toDate
            val matchesSim = selectedSimFilter == SIM_FILTER_ALL || call.simID == selectedSimFilter
            matchesFrom && matchesTo && matchesSim
        }

        val typeFiltered = when (selectedCallTypeFilter) {
            FILTER_MISSED -> dateAndSimFiltered.filter { it.type == Calls.MISSED_TYPE }
            FILTER_INCOMING -> dateAndSimFiltered.filter { it.type == Calls.INCOMING_TYPE }
            FILTER_OUTGOING -> dateAndSimFiltered.filter { it.type == Calls.OUTGOING_TYPE }
            FILTER_REJECTED -> dateAndSimFiltered.filter { it.type == Calls.REJECTED_TYPE }
            FILTER_UNSAVED -> {
                val savedNumbers = (activity as? MainActivity)?.cachedContacts
                    ?.flatMap { contact -> contact.phoneNumbers.map { normalizeForGrouping(it.normalizedNumber) } }
                    ?.toHashSet()
                    .orEmpty()
                dateAndSimFiltered.filter {
                    it.isUnknownNumber ||
                        it.name == it.phoneNumber ||
                        (savedNumbers.isNotEmpty() && normalizeForGrouping(it.phoneNumber) !in savedNumbers)
                }
            }
            else -> dateAndSimFiltered
        }

        // Group by smart-normalized phone number (+919848998489 == 09848998489)
        val groupedByNumber = LinkedHashMap<String, MutableList<RecentCall>>()
        for (call in typeFiltered) {
            val key = normalizeForGrouping(call.phoneNumber)
            groupedByNumber.getOrPut(key) { mutableListOf() }.add(call)
        }

        return groupedByNumber.values.map { numberCalls ->
            val latest = numberCalls.first()
            val isLatestMissed = latest.type == Calls.MISSED_TYPE || latest.type == Calls.REJECTED_TYPE
            if (isLatestMissed) {
                val consecutiveMissed = numberCalls.takeWhile {
                    it.type == Calls.MISSED_TYPE || it.type == Calls.REJECTED_TYPE
                }
                if (consecutiveMissed.size > 1) {
                    latest.copy(groupedCalls = consecutiveMissed.toMutableList())
                } else {
                    latest.copy(groupedCalls = null)
                }
            } else {
                latest.copy(groupedCalls = null)
            }
        }.sortedByDescending { it.startTS }
    }

    private fun updateFilterTabStyles() {
        if (filterTextColor == 0 && filterProperPrimaryColor == 0) return

        val tabs = listOf(
            Triple(binding.filterTabAll, FILTER_ALL, filterProperPrimaryColor),
            Triple(binding.filterTabMissed, FILTER_MISSED, COLOR_MISSED),
            Triple(binding.filterTabIncoming, FILTER_INCOMING, COLOR_INCOMING),
            Triple(binding.filterTabOutgoing, FILTER_OUTGOING, COLOR_OUTGOING),
            Triple(binding.filterTabRejected, FILTER_REJECTED, COLOR_REJECTED),
            Triple(binding.filterTabUnsaved, FILTER_UNSAVED, COLOR_UNSAVED)
        )
        val cornerRadius = resources.getDimension(org.fossify.commons.R.dimen.activity_margin)
        tabs.forEach { (tab, filter, color) ->
            val isSelected = filter == selectedCallTypeFilter
            styleFilterTab(tab, isSelected, color, cornerRadius)
        }
    }

    private fun styleFilterTab(tab: TextView, isSelected: Boolean, activeColor: Int, cornerRadius: Float) {
        val bg = GradientDrawable().apply {
            this.cornerRadius = cornerRadius
            if (isSelected) {
                setColor(activeColor)
            } else {
                setColor(activeColor.adjustAlpha(0.12f))
            }
        }
        tab.background = bg
        tab.setTextColor(
            if (isSelected) activeColor.getContrastColor() else filterTextColor
        )
    }

    override fun setupColors(textColor: Int, primaryColor: Int, properPrimaryColor: Int) {
        filterTextColor = textColor
        filterProperPrimaryColor = properPrimaryColor

        binding.recentsPlaceholder.setTextColor(textColor)
        binding.recentsPlaceholder2.setTextColor(properPrimaryColor)
        updateSimIconColor()
        updateFilterTabStyles()

        recentsAdapter?.apply {
            updateTextColor(textColor)
            initDrawables()
        }
    }

    override fun refreshItems(invalidate: Boolean, callback: (() -> Unit)?) {
        if (invalidate) {
            allRecentCalls = emptyList()
        }

        refreshCallLog(loadAll = false) {
            binding.recentsList.runAfterAnimations {
                refreshCallLog(loadAll = true)
            }
        }
    }

    private fun normalizeForGrouping(phoneNumber: String): String {
        val digits = phoneNumber.filter { it.isDigit() }
        return if (digits.length >= 10) {
            digits.takeLast(10)
        } else {
            digits.ifEmpty { phoneNumber }
        }
    }

    override fun onSearchClosed() {
        searchQuery = null
        applyCurrentFilters(resetLimit = true)
    }

    override fun onSearchQueryChanged(text: String) {
        searchQuery = text
        applyCurrentFilters(resetLimit = true)
    }

    @Suppress("UNCHECKED_CAST")
    private fun updateSearchResult() {
        ensureBackgroundThread {
            val fixedText = searchQuery!!.trim().replace("\\s+".toRegex(), " ")
            val recentCalls = allRecentCalls
                .filterIsInstance<RecentCall>()
                .filter {
                    it.name.contains(fixedText, true) || it.doesContainPhoneNumber(fixedText)
                }
                .sortedWith(
                    compareByDescending<RecentCall> { it.dayCode }
                        .thenByDescending { it.name.startsWith(fixedText, true) }
                        .thenByDescending { it.startTS }
                )

            prepareCallLog(recentCalls) {
                activity?.runOnUiThread {
                    showOrHidePlaceholder(recentCalls.isEmpty())
                    recentsAdapter?.updateItems(it, fixedText)
                }
            }
        }
    }

    private fun requestCallLogPermission() {
        activity?.handlePermission(PERMISSION_READ_CALL_LOG) {
            if (it) {
                binding.recentsPlaceholder.text = context.getString(R.string.no_previous_calls)
                binding.recentsPlaceholder2.beGone()
                refreshCallLog()
            }
        }
    }

    private fun showOrHidePlaceholder(show: Boolean) {
        if (show && !binding.progressIndicator.isVisible()) {
            binding.recentsPlaceholder.beVisible()
        } else {
            binding.recentsPlaceholder.beGone()
        }
    }

    private fun gotRecents(recents: List<CallLogItem>) {
        if (recents.isEmpty() && isInitialLoad && context.hasPermission(PERMISSION_READ_CALL_LOG)) {
            binding.progressIndicator.show()
            binding.recentsPlaceholder.beGone()
            binding.recentsClearFilters.beGone()
            binding.recentsList.beGone()
            return
        }

        binding.progressIndicator.hide()
        if (recents.isEmpty()) {
            val hasActiveFilters = selectedCallTypeFilter != FILTER_ALL ||
                selectedSimFilter != SIM_FILTER_ALL ||
                context.config.callLogFilterFromDate > 0L ||
                context.config.callLogFilterToDate > 0L
            binding.apply {
                showOrHidePlaceholder(true)
                recentsPlaceholder2.beGoneIf(context.hasPermission(PERMISSION_READ_CALL_LOG))
                recentsClearFilters.beVisibleIf(hasActiveFilters && context.hasPermission(PERMISSION_READ_CALL_LOG))
                recentsClearFilters.setTextColor(filterProperPrimaryColor)
                recentsList.beGone()
            }
        } else {
            isInitialLoad = false
            binding.apply {
                showOrHidePlaceholder(false)
                recentsPlaceholder2.beGone()
                recentsClearFilters.beGone()
                recentsList.beVisible()
            }

            if (binding.recentsList.adapter == null) {
                recentsAdapter = RecentCallsAdapter(
                    activity = activity as SimpleActivity,
                    recyclerView = binding.recentsList,
                    refreshItemsListener = this,
                    showOverflowMenu = true,
                    itemDelete = { deleted ->
                        allRecentCalls = allRecentCalls.filter { it !in deleted }
                    },
                    itemClick = {
                        val recentCall = it as RecentCall
                        activity?.startCallWithConfirmationCheck(recentCall.phoneNumber, recentCall.name)
                    },
                    profileIconClick = {
                        val recentCall = it as RecentCall
                        val contact = findContactByCall(recentCall)
                        if (contact != null) {
                            activity?.startContactDetailsIntent(contact)
                        } else {
                            activity?.startAddContactIntent(recentCall.phoneNumber)
                        }
                    }
                )

                binding.recentsList.adapter = recentsAdapter
                recentsAdapter?.updateItems(recents)
            } else {
                recentsAdapter?.updateItems(recents)
            }
        }
    }

    private fun refreshCallLog(loadAll: Boolean = false, callback: (() -> Unit)? = null) {
        getRecentCalls(loadAll) {
            allRecentCalls = it
            if (loadAll || it.isNotEmpty()) {
                isInitialLoad = false
            }
            applyCurrentFilters(resetLimit = !loadAll)
            callback?.invoke()
        }
    }

    private fun getRecentCalls(loadAll: Boolean, callback: (List<CallLogItem>) -> Unit) {
        val queryCount = if (loadAll) Int.MAX_VALUE else RecentsHelper.QUERY_LIMIT
        val existingRecentCalls = allRecentCalls.filterIsInstance<RecentCall>()

        recentsHelper.getRecentCalls(existingRecentCalls, queryCount) {
            prepareCallLog(it, callback)
        }
    }

    private fun prepareCallLog(calls: List<RecentCall>, callback: (List<CallLogItem>) -> Unit) {
        if (calls.isEmpty()) {
            callback(emptyList())
            return
        }

        val cached = (activity as? MainActivity)?.cachedContacts
        if (!cached.isNullOrEmpty()) {
            ensureBackgroundThread {
                val privateContacts = getPrivateContacts()
                val updatedCalls = updateNamesIfEmpty(
                    calls = maybeFilterPrivateCalls(calls, privateContacts),
                    contacts = cached,
                    privateContacts = privateContacts
                )
                callback(groupCallsByDate(updatedCalls))
            }
        } else {
            ContactsHelper(context).getContacts(showOnlyContactsWithNumbers = true) { contacts ->
                ensureBackgroundThread {
                    val privateContacts = getPrivateContacts()
                    val updatedCalls = updateNamesIfEmpty(
                        calls = maybeFilterPrivateCalls(calls, privateContacts),
                        contacts = contacts,
                        privateContacts = privateContacts
                    )
                    callback(groupCallsByDate(updatedCalls))
                }
            }
        }
    }

    private fun getPrivateContacts(): ArrayList<Contact> {
        val privateCursor = context.getMyContactsCursor(favoritesOnly = false, withPhoneNumbersOnly = true)
        return MyContactsContentProvider.getContacts(context, privateCursor)
    }

    private fun maybeFilterPrivateCalls(calls: List<RecentCall>, privateContacts: List<Contact>): List<RecentCall> {
        val ignoredSources = context.baseConfig.ignoredContactSources
        return if (SMT_PRIVATE in ignoredSources) {
            val privateNumbers = privateContacts.flatMap { it.phoneNumbers }.map { it.value }
            calls.filterNot { it.phoneNumber in privateNumbers }
        } else {
            calls
        }
    }

    private fun updateNamesIfEmpty(calls: List<RecentCall>, contacts: List<Contact>, privateContacts: List<Contact>): List<RecentCall> {
        if (calls.isEmpty()) return mutableListOf()

        val contactByNumber = HashMap<String, Contact>(contacts.size)
        for (contact in contacts) {
            val number = contact.phoneNumbers.firstOrNull()?.normalizedNumber ?: continue
            contactByNumber.putIfAbsent(number, contact)
        }

        return calls.map { call ->
            if (call.phoneNumber == call.name) {
                val privateContact = privateContacts.firstOrNull { it.doesContainPhoneNumber(call.phoneNumber) }
                val contact = contactByNumber[call.phoneNumber]
                val cnapName = context.config.getCnapName(call.phoneNumber)

                when {
                    privateContact != null -> {
                        context.config.removeCnapName(call.phoneNumber)
                        withUpdatedName(call = call, name = privateContact.getNameToDisplay())
                    }
                    contact != null -> {
                        context.config.removeCnapName(call.phoneNumber)
                        withUpdatedName(call = call, name = contact.getNameToDisplay())
                    }
                    !cnapName.isNullOrEmpty() -> withUpdatedName(call = call, name = cnapName)
                    else -> call
                }
            } else {
                call
            }
        }
    }

    private fun withUpdatedName(call: RecentCall, name: String): RecentCall {
        return call.copy(
            name = name,
            groupedCalls = call.groupedCalls
                ?.map { it.copy(name = name) }
                ?.toMutableList()
                ?.ifEmpty { null }
        )
    }

    private fun groupCallsByDate(recentCalls: List<RecentCall>): MutableList<CallLogItem> {
        val callLog = mutableListOf<CallLogItem>()
        var lastDayCode = ""
        for (call in recentCalls) {
            val currentDayCode = call.dayCode
            if (currentDayCode != lastDayCode) {
                callLog += CallLogItem.Date(timestamp = call.startTS, dayCode = currentDayCode)
                lastDayCode = currentDayCode
            }

            callLog += call
        }

        return callLog
    }

    private fun findContactByCall(recentCall: RecentCall): Contact? {
        return (activity as MainActivity).cachedContacts.find { it.name == recentCall.name && it.doesHavePhoneNumber(recentCall.phoneNumber) }
    }
}
