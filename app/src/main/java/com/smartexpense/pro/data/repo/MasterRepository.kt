package com.smartexpense.pro.data.repo

import android.content.Context
import com.smartexpense.pro.R
import com.smartexpense.pro.data.db.AppDatabase
import com.smartexpense.pro.data.db.BudgetEntity
import com.smartexpense.pro.data.db.CategoryEntity
import com.smartexpense.pro.data.db.PartyEntity
import com.smartexpense.pro.data.db.PaymentMethodEntity
import com.smartexpense.pro.domain.Permission
import com.smartexpense.pro.domain.PaymentKind
import com.smartexpense.pro.domain.TxType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private const val PALETTE_KEY = "category_palette_v5"

class InUseException(val count: Int) : IllegalStateException("Item is used by $count records")

/**
 * "Colour by category": 12 clearly different colours (no yellow). Each works on the white and the
 * dark theme and carries a white icon (all checked for at least 3:1 contrast).
 */
val CATEGORY_COLORS: List<Long> = listOf(
    0xFF2F78C4, // blue
    0xFFC2416E, // pink
    0xFF168A66, // teal
    0xFF6B62D0, // purple
    0xFFC9542B, // coral
    0xFF4F8A1E, // green
    0xFFA8439A, // magenta
    0xFF1A86A0, // cyan
    0xFFCC3E3D, // red
    0xFF5560D6, // indigo
    0xFF8E5E42, // brown
    0xFF56707F, // slate
)

/** Income categories use the "money in" colours (green, teal, cyan); expenses use the rest first. */
val INCOME_COLORS: List<Long> = listOf(0xFF4F8A1E, 0xFF168A66, 0xFF1A86A0)
val EXPENSE_COLORS: List<Long> = listOf(
    0xFF2F78C4, 0xFFC2416E, 0xFF6B62D0, 0xFFC9542B, 0xFFA8439A, 0xFFCC3E3D,
    0xFF5560D6, 0xFF8E5E42, 0xFF56707F, 0xFF1A86A0, 0xFF168A66, 0xFF4F8A1E,
)

/** Colours the app seeded in earlier versions; categories still using one get the new palette once. */
private val LEGACY_SEED_COLORS: Set<Long> = setOf(
    0xFF1D4ED8, 0xFF0E7490, 0xFF7C3AED, 0xFFC2410C, 0xFF047857, 0xFFBE185D,
    0xFF4338CA, 0xFFB45309, 0xFF475569, 0xFF0369A1, 0xFF9333EA, 0xFF15803D,
    0xFF3E4539, 0xFFDE6E4B, 0xFFB38F2A, 0xFF6B7363, 0xFFA3593F, 0xFF6E8B5E,
    0xFF4F6E6A, 0xFF7D5A6B, 0xFF8E9180, 0xFF5E6657, 0xFFC97B3C, 0xFF2C5A27,
    0xFF23272A, 0xFFE2704C, 0xFF3A6B4F, 0xFF61686C, 0xFFB8553A, 0xFF5D7A8C,
    0xFF8A8F88, 0xFFC9A08F, 0xFF3A3F41, 0xFF2E6B3A,
)

/** Categories, subcategories, payment methods, parties and budgets. */
@Singleton
class MasterRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val session: SessionManager,
    private val audit: AuditLogger,
) {
    private val categories = db.categoryDao()
    private val methods = db.paymentMethodDao()
    private val parties = db.partyDao()
    private val budgets = db.budgetDao()

    fun observeCategories(): Flow<List<CategoryEntity>> = categories.observeActive()
    fun observeAllCategories(): Flow<List<CategoryEntity>> = categories.observeAll()
    fun observePaymentMethods(): Flow<List<PaymentMethodEntity>> = methods.observeActive()
    fun observeAllPaymentMethods(): Flow<List<PaymentMethodEntity>> = methods.observeAll()
    fun observeParties(): Flow<List<PartyEntity>> = parties.observeActive()
    fun observeAllParties(): Flow<List<PartyEntity>> = parties.observeAll()
    fun observeBudgets(): Flow<List<BudgetEntity>> = budgets.observeAll()

    suspend fun categoryById(id: Long) = categories.byId(id)

    suspend fun saveCategory(c: CategoryEntity): Long = withContext(Dispatchers.IO) {
        session.require(Permission.MANAGE_MASTERS)
        if (c.name.isBlank()) throw ValidationException("name", "Name is required", R.string.v_name_is_required)
        if (c.parentId != null) {
            val parent = categories.byId(c.parentId) ?: throw ValidationException("parent", "Parent not found", R.string.v_parent_not_found)
            if (parent.parentId != null) throw ValidationException("parent", "Subcategories cannot be nested", R.string.v_subcategories_cannot_be_nested)
        }
        val id = categories.upsert(c.copy(name = c.name.trim()))
        val savedId = if (c.id == 0L) id else c.id
        audit.log(if (c.id == 0L) "CREATE" else "UPDATE", if (c.parentId == null) "category" else "subcategory", savedId, c.name)
        savedId
    }

    /** Deletes when unused; otherwise archives so history stays intact. Returns true if archived. */
    suspend fun deleteCategory(c: CategoryEntity): Boolean = withContext(Dispatchers.IO) {
        session.require(Permission.MANAGE_MASTERS)
        val used = categories.usageCount(c.id) + categories.childCount(c.id)
        if (used > 0) {
            categories.upsert(c.copy(archived = true))
            audit.log("ARCHIVE", "category", c.id, c.name)
            true
        } else {
            categories.delete(c)
            audit.log("DELETE", "category", c.id, c.name)
            false
        }
    }

    suspend fun savePaymentMethod(m: PaymentMethodEntity): Long = withContext(Dispatchers.IO) {
        session.require(Permission.MANAGE_MASTERS)
        if (m.name.isBlank()) throw ValidationException("name", "Name is required", R.string.v_name_is_required)
        if (m.kind == PaymentKind.UPI && m.details.isNotBlank() && !Regex("^[A-Za-z0-9._-]{2,}@[A-Za-z]{2,}$").matches(m.details.trim())) {
            throw ValidationException("details", "Invalid UPI ID", R.string.v_invalid_upi_id)
        }
        val id = methods.upsert(m.copy(name = m.name.trim(), details = m.details.trim()))
        val savedId = if (m.id == 0L) id else m.id
        audit.log(if (m.id == 0L) "CREATE" else "UPDATE", "payment_method", savedId, "${m.name} (${m.kind})")
        savedId
    }

    suspend fun deletePaymentMethod(m: PaymentMethodEntity): Boolean = withContext(Dispatchers.IO) {
        session.require(Permission.MANAGE_MASTERS)
        if (methods.usageCount(m.id) > 0) {
            methods.upsert(m.copy(archived = true)); audit.log("ARCHIVE", "payment_method", m.id, m.name); true
        } else {
            methods.delete(m); audit.log("DELETE", "payment_method", m.id, m.name); false
        }
    }

    suspend fun saveParty(p: PartyEntity): Long = withContext(Dispatchers.IO) {
        session.require(Permission.MANAGE_MASTERS)
        if (p.name.isBlank()) throw ValidationException("name", "Name is required", R.string.v_name_is_required)
        val gstin = p.gstin.trim().uppercase()
        if (gstin.isNotEmpty() && !GSTIN_REGEX.matches(gstin)) throw ValidationException("gstin", "Invalid GSTIN", R.string.v_invalid_gstin)
        if (p.phone.isNotBlank() && !Regex("^[+0-9 -]{6,15}$").matches(p.phone.trim())) throw ValidationException("phone", "Invalid phone", R.string.v_invalid_phone)
        val id = parties.upsert(p.copy(name = p.name.trim(), gstin = gstin, phone = p.phone.trim()))
        val savedId = if (p.id == 0L) id else p.id
        audit.log(if (p.id == 0L) "CREATE" else "UPDATE", "party", savedId, "${p.name} (${p.kind})")
        savedId
    }

    suspend fun deleteParty(p: PartyEntity): Boolean = withContext(Dispatchers.IO) {
        session.require(Permission.MANAGE_MASTERS)
        if (parties.usageCount(p.id) > 0) {
            parties.upsert(p.copy(archived = true)); audit.log("ARCHIVE", "party", p.id, p.name); true
        } else {
            parties.delete(p); audit.log("DELETE", "party", p.id, p.name); false
        }
    }

    suspend fun saveBudget(b: BudgetEntity) = withContext(Dispatchers.IO) {
        session.require(Permission.MANAGE_BUDGETS)
        if (b.monthlyLimit <= 0) throw ValidationException("limit", "Budget must be greater than zero", R.string.v_budget_must_be_greater_than_zero)
        val existing = budgets.all().firstOrNull { it.categoryId == b.categoryId && it.id != b.id }
        val toSave = if (existing != null && b.id == 0L) b.copy(id = existing.id) else b
        budgets.upsert(toSave)
        audit.log("SAVE", "budget", toSave.id.takeIf { it != 0L }, "category=${b.categoryId} limit=${b.monthlyLimit}")
    }

    suspend fun deleteBudget(b: BudgetEntity) = withContext(Dispatchers.IO) {
        session.require(Permission.MANAGE_BUDGETS)
        budgets.delete(b)
        audit.log("DELETE", "budget", b.id)
    }

    /**
     * One-time update for existing data: categories that still have an old default colour get the
     * new category palette (sub-categories follow their parent). Colours a user chose are kept.
     */
    suspend fun applyCategoryPaletteOnce() {
        val prefs = context.getSharedPreferences("se_ui", Context.MODE_PRIVATE)
        if (prefs.getBoolean(PALETTE_KEY, false)) return
        val all = categories.all()
        if (all.isEmpty()) return // fresh install: seeding uses the new palette
        var i = 0
        var inc = 0
        var exp = 0
        val newColor = HashMap<Long, Long>()
        all.filter { it.parentId == null }.sortedWith(compareBy({ it.type }, { it.id })).forEach { c ->
            if (c.colorArgb in LEGACY_SEED_COLORS) {
                val nc = if (c.type == TxType.INCOME) INCOME_COLORS[inc++ % INCOME_COLORS.size] else EXPENSE_COLORS[exp++ % EXPENSE_COLORS.size]
                newColor[c.id] = nc
                categories.setColor(c.id, nc)
            }
        }
        all.filter { it.parentId != null && it.colorArgb in LEGACY_SEED_COLORS }.forEach { c ->
            categories.setColor(c.id, newColor[c.parentId] ?: CATEGORY_COLORS[i++ % CATEGORY_COLORS.size])
        }
        prefs.edit().putBoolean(PALETTE_KEY, true).apply()
    }

    companion object {
        /** Makes [applyCategoryPaletteOnce] check the categories again (after a restore). */
        fun resetCategoryPalette(context: Context) {
            context.getSharedPreferences("se_ui", Context.MODE_PRIVATE).edit().remove(PALETTE_KEY).apply()
        }
    }

    /** Seeds localized default masters on first run. Called inside the setup transaction. */
    suspend fun seedDefaultsIfEmpty() {
        if (categories.all().isNotEmpty()) return
        fun s(id: Int) = context.getString(id)
        var colorIdx = 0
        var incomeIdx = 0
        fun color() = EXPENSE_COLORS[colorIdx++ % EXPENSE_COLORS.size]
        fun incomeColor() = INCOME_COLORS[incomeIdx++ % INCOME_COLORS.size]
        data class Seed(val name: Int, val icon: String, val children: List<Int> = emptyList())
        val expenseTree = listOf(
            Seed(R.string.seed_rent, "home"),
            Seed(R.string.seed_salaries, "people"),
            Seed(R.string.seed_utilities, "bolt", listOf(R.string.seed_electricity, R.string.seed_water, R.string.seed_phone_internet)),
            Seed(R.string.seed_purchases, "cart", listOf(R.string.seed_raw_material, R.string.seed_stock)),
            Seed(R.string.seed_transport, "truck", listOf(R.string.seed_fuel, R.string.seed_freight)),
            Seed(R.string.seed_office, "work", listOf(R.string.seed_stationery, R.string.seed_repairs)),
            Seed(R.string.seed_marketing, "campaign"),
            Seed(R.string.seed_food, "restaurant"),
            Seed(R.string.seed_taxes_fees, "tax"),
            Seed(R.string.seed_misc, "more"),
        )
        for ((parent, icon, children) in expenseTree) {
            val c = color()
            val pid = categories.upsert(CategoryEntity(name = s(parent), type = TxType.EXPENSE, colorArgb = c, iconKey = icon))
            if (children.isNotEmpty()) {
                categories.insertAll(children.map { CategoryEntity(name = s(it), parentId = pid, type = TxType.EXPENSE, colorArgb = c) })
            }
        }
        listOf(R.string.seed_sales to "store", R.string.seed_services to "handshake", R.string.seed_other_income to "savings").forEach { (n, icon) ->
            categories.upsert(CategoryEntity(name = s(n), type = TxType.INCOME, colorArgb = incomeColor(), iconKey = icon))
        }
        methods.insertAll(
            listOf(
                PaymentMethodEntity(name = s(R.string.seed_cash), kind = PaymentKind.CASH),
                PaymentMethodEntity(name = s(R.string.seed_bank), kind = PaymentKind.BANK),
                PaymentMethodEntity(name = s(R.string.seed_upi), kind = PaymentKind.UPI),
                PaymentMethodEntity(name = s(R.string.seed_card), kind = PaymentKind.CARD),
            )
        )
    }

    companion object {
        val GSTIN_REGEX = Regex("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$")
    }
}
