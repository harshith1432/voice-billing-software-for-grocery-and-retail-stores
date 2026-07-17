package com.example.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

// --- Room Entities ---

@Entity(tableName = "products")
data class Product(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val category: String,
    val price: Double,
    val unit: String,
    val stock: Double,
    val gstRate: Double, // e.g. 0.05, 0.12, 0.18
    val aliases: String // comma separated synonyms like "chini, sugar, sakkare"
)

@Entity(tableName = "bills")
data class Bill(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val billNumber: String,
    val customerName: String,
    val customerPhone: String,
    val date: Long = System.currentTimeMillis(),
    val subtotal: Double,
    val discount: Double,
    val tax: Double,
    val total: Double,
    val paymentMode: String, // e.g. "Cash", "UPI", "Card", "Split"
    val isSynced: Boolean = false
)

@Entity(tableName = "bill_items")
data class BillItem(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val billId: Int,
    val productId: Int,
    val productName: String,
    val quantity: Double,
    val price: Double,
    val unit: String,
    val tax: Double,
    val total: Double
)

@Entity(tableName = "customers")
data class Customer(
    @PrimaryKey val phone: String,
    val name: String,
    val creditBalance: Double = 0.0,
    val loyaltyPoints: Int = 0
)

@Entity(tableName = "voice_accuracy_logs")
data class VoiceAccuracyLog(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val rawTranscript: String,
    val parsedItemsCount: Int,
    val accuracy: Int, // e.g. 95%
    val confidenceScore: Double // e.g. 0.95
)

// --- DAOs ---

@Dao
interface ProductDao {
    @Query("SELECT * FROM products ORDER BY name ASC")
    fun getAllProducts(): Flow<List<Product>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProduct(product: Product)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProducts(products: List<Product>)

    @Update
    suspend fun updateProduct(product: Product)

    @Delete
    suspend fun deleteProduct(product: Product)

    @Query("SELECT * FROM products WHERE id = :id")
    suspend fun getProductById(id: Int): Product?

    @Query("UPDATE products SET stock = stock - :quantity WHERE id = :id")
    suspend fun reduceStock(id: Int, quantity: Double)
}

@Dao
interface BillDao {
    @Query("SELECT * FROM bills ORDER BY date DESC")
    fun getAllBills(): Flow<List<Bill>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBill(bill: Bill): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBillItem(item: BillItem)

    @Query("SELECT * FROM bill_items WHERE billId = :billId")
    suspend fun getItemsForBill(billId: Int): List<BillItem>

    @Query("SELECT * FROM bills WHERE id = :billId")
    suspend fun getBillById(billId: Int): Bill?

    @Query("UPDATE bills SET isSynced = 1 WHERE id = :billId")
    suspend fun markSynced(billId: Int)
}

@Dao
interface CustomerDao {
    @Query("SELECT * FROM customers ORDER BY name ASC")
    fun getAllCustomers(): Flow<List<Customer>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomer(customer: Customer)

    @Query("UPDATE customers SET creditBalance = creditBalance + :amount WHERE phone = :phone")
    suspend fun adjustCreditBalance(phone: String, amount: Double)
}

@Dao
interface VoiceLogDao {
    @Query("SELECT * FROM voice_accuracy_logs ORDER BY timestamp DESC")
    fun getAllLogs(): Flow<List<VoiceAccuracyLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: VoiceAccuracyLog)
}

// --- AppDatabase ---

@Database(
    entities = [Product::class, Bill::class, BillItem::class, Customer::class, VoiceAccuracyLog::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao
    abstract fun billDao(): BillDao
    abstract fun customerDao(): CustomerDao
    abstract fun voiceLogDao(): VoiceLogDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "vani_billing_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
