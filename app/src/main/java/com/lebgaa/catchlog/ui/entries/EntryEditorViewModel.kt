package com.lebgaa.catchlog.ui.entries

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.model.CatchInput
import com.lebgaa.catchlog.domain.model.ExpenseCategory
import com.lebgaa.catchlog.domain.model.ExpenseInput
import com.lebgaa.catchlog.domain.model.FishSpecies
import com.lebgaa.catchlog.domain.model.FishSpeciesCatalog
import com.lebgaa.catchlog.domain.model.SaleInput
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.repository.BusinessRepository
import com.lebgaa.catchlog.domain.repository.TripEntryRepository
import com.lebgaa.catchlog.domain.repository.TripRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode
import com.lebgaa.catchlog.domain.validation.CatchValidationResult
import com.lebgaa.catchlog.domain.validation.EntryValidator
import com.lebgaa.catchlog.domain.validation.ExpenseValidationResult
import com.lebgaa.catchlog.domain.validation.SaleValidationResult
import com.lebgaa.catchlog.ui.common.FormParsers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class EntryEditorUiState(
    val species: String = "",
    val availableSaleSpecies: List<FishSpecies> = emptyList(),
    val tripHasCatches: Boolean = false,
    val weightText: String = "",
    val qualityGrade: String = "",
    val notes: String = "",
    val amountText: String = "",
    val category: ExpenseCategory = ExpenseCategory.FUEL,
    val dateTimeText: String = "",
    val buyerName: String = "",
    val currencyCode: String = "",
    val errors: Map<String, FieldError> = emptyMap(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val isDeleting: Boolean = false,
    val isReadOnly: Boolean = true,
    val isEditing: Boolean = false,
    @param:StringRes val errorRes: Int? = null,
)

sealed interface EntryEditorEvent {
    data object Saved : EntryEditorEvent
    data object Deleted : EntryEditorEvent
}

class EntryEditorViewModel(
    private val tripEntryRepository: TripEntryRepository,
    private val tripRepository: TripRepository,
    private val businessRepository: BusinessRepository,
    private val membershipProvider: MembershipProvider,
    private val tripId: String,
    private val type: EntryType,
    private val entryId: String?,
    private val workScope: CoroutineScope? = null,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private val hasSavedDraft = listOf(
        KEY_SPECIES,
        KEY_WEIGHT,
        KEY_QUALITY,
        KEY_NOTES,
        KEY_AMOUNT,
        KEY_CATEGORY,
        KEY_DATETIME,
        KEY_BUYER,
    ).any { savedStateHandle.contains(it) }

    private val restoredCategory = savedStateHandle.get<String>(KEY_CATEGORY)
        ?.let { name -> ExpenseCategory.entries.firstOrNull { it.name == name } }
        ?: ExpenseCategory.FUEL

    private val _state = MutableStateFlow(
        EntryEditorUiState(
            species = savedStateHandle[KEY_SPECIES] ?: "",
            weightText = savedStateHandle[KEY_WEIGHT] ?: "",
            qualityGrade = savedStateHandle[KEY_QUALITY] ?: "",
            notes = savedStateHandle[KEY_NOTES] ?: "",
            amountText = savedStateHandle[KEY_AMOUNT] ?: "",
            category = restoredCategory,
            dateTimeText = savedStateHandle[KEY_DATETIME] ?: "",
            buyerName = savedStateHandle[KEY_BUYER] ?: "",
            isEditing = !entryId.isNullOrBlank(),
        ),
    )
    val state: StateFlow<EntryEditorUiState> = _state

    private val _events = Channel<EntryEditorEvent>(Channel.BUFFERED)
    val events: Flow<EntryEditorEvent> = _events.receiveAsFlow()

    init {
        val scope = workScope ?: viewModelScope
        scope.launch {
            val trip = tripRepository.observeTrip(tripId).first()
            val membership = membershipProvider.currentMembership()
            val business = businessRepository.observeBusiness().first()
            val canMutate = trip != null &&
                membership != null &&
                membership.role == UserRole.CAPTAIN &&
                trip.businessId == membership.businessId &&
                trip.captainId == membership.userId &&
                trip.deletedAt == null &&
                (trip.status == TripStatus.DRAFT || trip.status == TripStatus.ACTIVE)
            if (trip == null) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    errorRes = R.string.entry_not_found,
                )
                return@launch
            }
            val currencyCode = business?.currencyCode.orEmpty()
            val entries = if (type == EntryType.SALE || !entryId.isNullOrBlank()) {
                tripEntryRepository.observeEntries(tripId).first()
            } else {
                null
            }
            val tripCatches = entries?.catches.orEmpty()
            val availableSaleSpecies = if (type == EntryType.SALE) {
                FishSpeciesCatalog.filterByNames(tripCatches.map { it.species })
            } else {
                emptyList()
            }
            val tripHasCatches = type == EntryType.SALE && tripCatches.isNotEmpty()
            if (entryId.isNullOrBlank()) {
                _state.value = _state.value.copy(
                    availableSaleSpecies = availableSaleSpecies,
                    tripHasCatches = tripHasCatches,
                    isLoading = false,
                    isReadOnly = !canMutate,
                    currencyCode = currencyCode,
                    errorRes = if (canMutate) null else R.string.entry_read_only,
                )
                return@launch
            }
            val loadedEntries = requireNotNull(entries)
            when (type) {
                EntryType.CATCH -> {
                    val existing = loadedEntries.catches.firstOrNull { it.id == entryId }
                    if (existing == null) {
                        _state.value = _state.value.copy(
                            isLoading = false,
                            errorRes = R.string.entry_not_found,
                        )
                    } else if (hasSavedDraft) {
                        _state.value = _state.value.copy(
                            currencyCode = currencyCode,
                            isLoading = false,
                            isReadOnly = !canMutate,
                        )
                    } else {
                        _state.value = _state.value.copy(
                            species = existing.species,
                            weightText = existing.weightGrams.toString(),
                            qualityGrade = existing.qualityGrade.orEmpty(),
                            notes = existing.notes.orEmpty(),
                            currencyCode = currencyCode,
                            isLoading = false,
                            isReadOnly = !canMutate,
                        )
                    }
                }

                EntryType.EXPENSE -> {
                    val existing = loadedEntries.expenses.firstOrNull { it.id == entryId }
                    if (existing == null) {
                        _state.value = _state.value.copy(
                            isLoading = false,
                            errorRes = R.string.entry_not_found,
                        )
                    } else if (hasSavedDraft) {
                        _state.value = _state.value.copy(
                            currencyCode = currencyCode,
                            isLoading = false,
                            isReadOnly = !canMutate,
                        )
                    } else {
                        _state.value = _state.value.copy(
                            amountText = FormParsers.formatMinorForInput(existing.amountMinor),
                            category = existing.category,
                            dateTimeText = FormParsers.formatUtcDateTime(existing.incurredAt),
                            notes = existing.note.orEmpty(),
                            currencyCode = currencyCode,
                            isLoading = false,
                            isReadOnly = !canMutate,
                        )
                    }
                }

                EntryType.SALE -> {
                    val existing = loadedEntries.sales.firstOrNull { it.id == entryId }
                    if (existing == null) {
                        _state.value = _state.value.copy(
                            isLoading = false,
                            errorRes = R.string.entry_not_found,
                        )
                    } else if (hasSavedDraft) {
                        _state.value = _state.value.copy(
                            availableSaleSpecies = availableSaleSpecies,
                            tripHasCatches = tripHasCatches,
                            currencyCode = currencyCode,
                            isLoading = false,
                            isReadOnly = !canMutate,
                        )
                    } else {
                        _state.value = _state.value.copy(
                            species = existing.species,
                            availableSaleSpecies = availableSaleSpecies,
                            tripHasCatches = tripHasCatches,
                            weightText = existing.weightGrams.toString(),
                            buyerName = existing.buyerName.orEmpty(),
                            amountText = FormParsers.formatMinorForInput(existing.totalAmountMinor),
                            dateTimeText = FormParsers.formatUtcDateTime(existing.soldAt),
                            currencyCode = currencyCode,
                            isLoading = false,
                            isReadOnly = !canMutate,
                        )
                    }
                }
            }
        }
    }

    fun onSpeciesChanged(value: String) = updateField("species") { it.copy(species = value) }

    fun onWeightChanged(value: String) = updateField("weightGrams") { it.copy(weightText = value) }

    fun onQualityChanged(value: String) = updateField("qualityGrade") { it.copy(qualityGrade = value) }

    fun onNotesChanged(value: String) = updateField("note") { it.copy(notes = value) }

    fun onAmountChanged(value: String) = updateField("amountMinor") { it.copy(amountText = value) }

    fun onCategorySelected(category: ExpenseCategory) = updateField("category") {
        it.copy(category = category)
    }

    fun onDateTimeChanged(value: String) = updateField("dateTime") { it.copy(dateTimeText = value) }

    fun onBuyerChanged(value: String) = updateField("buyerName") { it.copy(buyerName = value) }

    fun save() {
        val current = _state.value
        if (current.isSaving || current.isDeleting || current.isLoading || current.isReadOnly) return
        when (type) {
            EntryType.CATCH -> saveCatch(current)
            EntryType.EXPENSE -> saveExpense(current)
            EntryType.SALE -> saveSale(current)
        }
    }

    private fun saveCatch(current: EntryEditorUiState) {
        val errors = mutableListOf<FieldError>()
        val species = current.species.trim()
        if (species.isEmpty()) errors += FieldError("species", ValidationCode.REQUIRED)

        val weightRaw = current.weightText.trim()
        val weightGrams: Long? = when {
            weightRaw.isEmpty() -> {
                errors += FieldError("weightGrams", ValidationCode.REQUIRED)
                null
            }

            !Regex("^-?\\d+$").matches(weightRaw) -> {
                errors += FieldError("weightGrams", ValidationCode.INVALID_FORMAT)
                null
            }

            weightRaw.toLongOrNull() == null || weightRaw.toLong() <= 0L -> {
                errors += FieldError("weightGrams", ValidationCode.OUT_OF_RANGE)
                null
            }

            else -> weightRaw.toLong()
        }

        val input = if (errors.isEmpty() && weightGrams != null) {
            when (
                val validation = EntryValidator.validateCatch(
                    CatchInput(
                        species = species,
                        weightGrams = weightGrams,
                        qualityGrade = current.qualityGrade,
                        notes = current.notes,
                    ),
                )
            ) {
                is CatchValidationResult.Invalid -> {
                    errors += validation.errors
                    null
                }

                is CatchValidationResult.Valid -> validation.input
            }
        } else {
            null
        }
        if (errors.isNotEmpty() || input == null) {
            _state.value = current.copy(errors = errors.associateBy { it.field }, errorRes = null)
            return
        }
        runSave(current) {
            if (entryId.isNullOrBlank()) tripEntryRepository.addCatch(tripId, input)
            else tripEntryRepository.updateCatch(entryId, input)
        }
    }

    private fun saveExpense(current: EntryEditorUiState) {
        val errors = mutableListOf<FieldError>()
        val rawAmount = current.amountText.trim()
        val amount = when {
            rawAmount.isEmpty() -> {
                errors += FieldError("amountMinor", ValidationCode.REQUIRED)
                null
            }

            Regex("^-\\d+(\\.\\d{1,2})?$").matches(rawAmount) -> {
                errors += FieldError("amountMinor", ValidationCode.OUT_OF_RANGE)
                null
            }

            else -> {
                val parsed = FormParsers.parseMoneyToMinorUnits(rawAmount)
                when {
                    parsed == null -> {
                        errors += FieldError("amountMinor", ValidationCode.INVALID_FORMAT)
                        null
                    }

                    parsed <= 0L -> {
                        errors += FieldError("amountMinor", ValidationCode.OUT_OF_RANGE)
                        null
                    }

                    else -> parsed
                }
            }
        }

        val dateRaw = current.dateTimeText.trim()
        val dateMillis = when {
            dateRaw.isEmpty() -> {
                errors += FieldError("incurredAt", ValidationCode.REQUIRED)
                null
            }

            else -> FormParsers.parseUtcDateTimeMillis(dateRaw).also {
                if (it == null) errors += FieldError("incurredAt", ValidationCode.INVALID_FORMAT)
                else if (it <= 0L) errors += FieldError("incurredAt", ValidationCode.OUT_OF_RANGE)
            }
        }

        val input = if (errors.isEmpty() && amount != null && dateMillis != null) {
            when (
                val validation = EntryValidator.validateExpense(
                    ExpenseInput(
                        category = current.category,
                        amountMinor = amount,
                        note = current.notes,
                        incurredAt = dateMillis,
                    ),
                )
            ) {
                is ExpenseValidationResult.Invalid -> {
                    errors += validation.errors
                    null
                }

                is ExpenseValidationResult.Valid -> validation.input
            }
        } else {
            null
        }
        if (errors.isNotEmpty() || input == null) {
            _state.value = current.copy(errors = errors.associateBy { it.field }, errorRes = null)
            return
        }
        runSave(current) {
            if (entryId.isNullOrBlank()) tripEntryRepository.addExpense(tripId, input)
            else tripEntryRepository.updateExpense(entryId, input)
        }
    }

    private fun saveSale(current: EntryEditorUiState) {
        val errors = mutableListOf<FieldError>()
        val species = current.species.trim()
        if (species.isEmpty()) errors += FieldError("species", ValidationCode.REQUIRED)

        val weightRaw = current.weightText.trim()
        val weightGrams: Long? = when {
            weightRaw.isEmpty() -> {
                errors += FieldError("weightGrams", ValidationCode.REQUIRED)
                null
            }

            !Regex("^-?\\d+$").matches(weightRaw) -> {
                errors += FieldError("weightGrams", ValidationCode.INVALID_FORMAT)
                null
            }

            weightRaw.toLongOrNull() == null || weightRaw.toLong() <= 0L -> {
                errors += FieldError("weightGrams", ValidationCode.OUT_OF_RANGE)
                null
            }

            else -> weightRaw.toLong()
        }

        val rawAmount = current.amountText.trim()
        val amount = when {
            rawAmount.isEmpty() -> {
                errors += FieldError("totalAmountMinor", ValidationCode.REQUIRED)
                null
            }

            Regex("^-\\d+(\\.\\d{1,2})?$").matches(rawAmount) -> {
                errors += FieldError("totalAmountMinor", ValidationCode.OUT_OF_RANGE)
                null
            }

            else -> {
                val parsed = FormParsers.parseMoneyToMinorUnits(rawAmount)
                when {
                    parsed == null -> {
                        errors += FieldError("totalAmountMinor", ValidationCode.INVALID_FORMAT)
                        null
                    }

                    parsed <= 0L -> {
                        errors += FieldError("totalAmountMinor", ValidationCode.OUT_OF_RANGE)
                        null
                    }

                    else -> parsed
                }
            }
        }

        val dateRaw = current.dateTimeText.trim()
        val dateMillis = when {
            dateRaw.isEmpty() -> {
                errors += FieldError("soldAt", ValidationCode.REQUIRED)
                null
            }

            else -> FormParsers.parseUtcDateTimeMillis(dateRaw).also {
                if (it == null) errors += FieldError("soldAt", ValidationCode.INVALID_FORMAT)
                else if (it <= 0L) errors += FieldError("soldAt", ValidationCode.OUT_OF_RANGE)
            }
        }

        val input = if (
            errors.isEmpty() &&
            weightGrams != null &&
            amount != null &&
            dateMillis != null
        ) {
            when (
                val validation = EntryValidator.validateSale(
                    SaleInput(
                        species = species,
                        weightGrams = weightGrams,
                        buyerName = current.buyerName,
                        totalAmountMinor = amount,
                        soldAt = dateMillis,
                    ),
                )
            ) {
                is SaleValidationResult.Invalid -> {
                    errors += validation.errors
                    null
                }

                is SaleValidationResult.Valid -> validation.input
            }
        } else {
            null
        }
        if (errors.isNotEmpty() || input == null) {
            _state.value = current.copy(errors = errors.associateBy { it.field }, errorRes = null)
            return
        }
        runSave(current) {
            if (entryId.isNullOrBlank()) tripEntryRepository.addSale(tripId, input)
            else tripEntryRepository.updateSale(entryId, input)
        }
    }

    private fun runSave(
        current: EntryEditorUiState,
        operation: suspend () -> AppResult<*>,
    ) {
        _state.value = current.copy(errors = emptyMap(), isSaving = true, errorRes = null)
        val scope = workScope ?: viewModelScope
        scope.launch {
            when (val result = operation()) {
                is AppResult.Success -> {
                    _state.value = _state.value.copy(isSaving = false)
                    _events.send(EntryEditorEvent.Saved)
                }

                is AppResult.Failure -> {
                    _state.value = _state.value.copy(
                        isSaving = false,
                        errors = (result.error as? AppError.Validation)
                            ?.fieldErrors?.associateBy { it.field }
                            .orEmpty(),
                        errorRes = failureRes(result.error),
                    )
                }
            }
        }
    }

    fun deleteEntry() {
        val current = _state.value
        if (entryId.isNullOrBlank() || current.isDeleting || current.isSaving || current.isReadOnly) return
        _state.value = current.copy(isDeleting = true, errorRes = null)
        val scope = workScope ?: viewModelScope
        scope.launch {
            val result: AppResult<*> = when (type) {
                EntryType.CATCH -> tripEntryRepository.deleteCatch(entryId)
                EntryType.EXPENSE -> tripEntryRepository.deleteExpense(entryId)
                EntryType.SALE -> tripEntryRepository.deleteSale(entryId)
            }
            when (result) {
                is AppResult.Success -> {
                    _state.value = _state.value.copy(isDeleting = false)
                    _events.send(EntryEditorEvent.Deleted)
                }

                is AppResult.Failure -> {
                    _state.value = _state.value.copy(
                        isDeleting = false,
                        errorRes = failureRes(result.error),
                    )
                }
            }
        }
    }

    private fun failureRes(error: AppError): Int = when (error) {
        is AppError.Validation -> R.string.auth_error_unexpected
        is AppError.InvalidTripState -> R.string.common_error_invalid_trip_state
        AppError.NotFound -> R.string.entry_not_found
        AppError.PermissionDenied -> R.string.auth_error_permission_denied
        AppError.NetworkRequired -> R.string.auth_error_network_required
        AppError.AuthenticationRequired -> R.string.auth_error_authentication_required
        else -> R.string.auth_error_unexpected
    }

    private fun updateField(field: String, transform: (EntryEditorUiState) -> EntryEditorUiState) {
        val current = _state.value
        if (current.isSaving || current.isDeleting || current.isLoading || current.isReadOnly) return
        val updated = transform(current)
        if (updated == current) return
        // Preserve contract field names for errors while accepting UI alias "dateTime".
        val errorKey = when (field) {
            "dateTime" -> if (type == EntryType.EXPENSE) "incurredAt" else "soldAt"
            else -> field
        }
        var remaining = current.errors - errorKey
        if (field == "note") remaining = remaining - "notes"
        val applied = updated.copy(errors = remaining, errorRes = null)
        _state.value = applied
        persistDraft(applied)
    }

    private fun persistDraft(state: EntryEditorUiState) {
        savedStateHandle[KEY_SPECIES] = state.species
        savedStateHandle[KEY_WEIGHT] = state.weightText
        savedStateHandle[KEY_QUALITY] = state.qualityGrade
        savedStateHandle[KEY_NOTES] = state.notes
        savedStateHandle[KEY_AMOUNT] = state.amountText
        savedStateHandle[KEY_CATEGORY] = state.category.name
        savedStateHandle[KEY_DATETIME] = state.dateTimeText
        savedStateHandle[KEY_BUYER] = state.buyerName
    }

    companion object {
        private const val KEY_SPECIES = "entryEditor.species"
        private const val KEY_WEIGHT = "entryEditor.weightText"
        private const val KEY_QUALITY = "entryEditor.qualityGrade"
        private const val KEY_NOTES = "entryEditor.notes"
        private const val KEY_AMOUNT = "entryEditor.amountText"
        private const val KEY_CATEGORY = "entryEditor.category"
        private const val KEY_DATETIME = "entryEditor.dateTimeText"
        private const val KEY_BUYER = "entryEditor.buyerName"

        fun factory(
            tripEntryRepository: TripEntryRepository,
            tripRepository: TripRepository,
            businessRepository: BusinessRepository,
            membershipProvider: MembershipProvider,
            tripId: String,
            type: EntryType,
            entryId: String?,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(EntryEditorViewModel::class.java))
                return EntryEditorViewModel(
                    tripEntryRepository,
                    tripRepository,
                    businessRepository,
                    membershipProvider,
                    tripId,
                    type,
                    entryId,
                ) as T
            }

            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(
                modelClass: Class<T>,
                extras: CreationExtras,
            ): T {
                require(modelClass.isAssignableFrom(EntryEditorViewModel::class.java))
                return EntryEditorViewModel(
                    tripEntryRepository,
                    tripRepository,
                    businessRepository,
                    membershipProvider,
                    tripId,
                    type,
                    entryId,
                    savedStateHandle = extras.createSavedStateHandle(),
                ) as T
            }
        }
    }
}
