package com.revelacode.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

@CapacitorPlugin(name = "RevelaLocalDatabase")
public class RevelaLocalDatabasePlugin extends Plugin {
    private LocalDatabase database;

    @Override
    public void load() {
        super.load();
        database = new LocalDatabase(getContext());
    }

    @PluginMethod
    public void saveRecord(PluginCall call) {
        try {
            JSONObject event = call.getObject("event");
            if (event == null) throw new IllegalArgumentException("event is required");
            database.saveRecord(event);
            JSObject result = new JSObject();
            result.put("saved", true);
            result.put("event_id", event.getString("event_id"));
            result.put("status", "pending");
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Local SQLite save failed: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void getDeviceId(PluginCall call) {
        try {
            JSONObject current = database.kvGet("device", "installation");
            String deviceId = current == null ? "" : current.optString("device_id", "");
            if (deviceId.trim().isEmpty()) {
                deviceId = java.util.UUID.randomUUID().toString();
                JSONObject saved = new JSONObject();
                saved.put("device_id", deviceId);
                database.kvPut("device", "installation", saved);
            }
            JSObject result = new JSObject();
            result.put("deviceId", deviceId);
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Could not establish the installation device ID: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void secureSessionGet(PluginCall call) {
        try {
            String key = required(call.getString("key"), "key");
            JSObject result = new JSObject();
            result.put("value", database.secureSessionGet(key));
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Could not read the encrypted session: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void secureSessionSet(PluginCall call) {
        try {
            String key = required(call.getString("key"), "key");
            String value = required(call.getString("value"), "value");
            database.secureSessionSet(key, value);
            JSObject result = new JSObject();
            result.put("saved", true);
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Could not save the encrypted session: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void secureSessionDelete(PluginCall call) {
        try {
            String key = required(call.getString("key"), "key");
            database.secureSessionDelete(key);
            JSObject result = new JSObject();
            result.put("saved", true);
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Could not clear the encrypted session: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void pendingBatch(PluginCall call) {
        try {
            String scope = required(call.getString("scope"), "scope");
            int limit = Math.max(1, Math.min(100, call.getInt("limit", 100)));
            JSArray items = database.pendingBatch(scope, limit);
            JSObject result = new JSObject();
            result.put("items", items);
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Could not read the SQLite sync queue: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void pendingCount(PluginCall call) {
        try {
            String scope = required(call.getString("scope"), "scope");
            JSObject result = new JSObject();
            result.put("count", database.pendingCount(scope));
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Could not count pending SQLite sync events: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void reconciliationList(PluginCall call) {
        try {
            String scope = required(call.getString("scope"), "scope");
            int limit = Math.max(1, Math.min(100, call.getInt("limit", 20)));
            JSObject result = new JSObject();
            result.put("items", database.reconciliationList(scope, limit));
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Could not read events awaiting reconciliation: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void approveReconciliation(PluginCall call) {
        try {
            String scope = required(call.getString("scope"), "scope");
            String eventId = required(call.getString("eventId"), "eventId");
            JSObject result = new JSObject();
            result.put("approved", database.approveReconciliation(scope, eventId));
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Could not approve safe retry: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void acknowledgeBatch(PluginCall call) {
        try {
            String scope = required(call.getString("scope"), "scope");
            JSArray ids = call.getArray("eventIds");
            database.acknowledge(scope, ids);
            JSObject result = new JSObject();
            result.put("saved", true);
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Could not acknowledge synced records: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void failBatch(PluginCall call) {
        try {
            String scope = required(call.getString("scope"), "scope");
            JSArray failed = call.getArray("failed");
            database.fail(scope, failed);
            JSObject result = new JSObject();
            result.put("saved", true);
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Could not persist sync failures: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void listRecords(PluginCall call) {
        try {
            String scope = required(call.getString("scope"), "scope");
            String entity = call.getString("entity", "");
            int limit = Math.max(1, Math.min(1000, call.getInt("limit", 500)));
            JSObject result = new JSObject();
            result.put("items", database.listRecords(scope, entity, limit));
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Could not read local records: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void kvGet(PluginCall call) {
        try {
            String store = required(call.getString("storeName"), "storeName");
            String key = required(call.getString("key"), "key");
            JSObject result = new JSObject();
            JSONObject value = database.kvGet(store, key);
            result.put("value", value);
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Could not read local workspace data: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void kvPut(PluginCall call) {
        try {
            String store = required(call.getString("storeName"), "storeName");
            String key = required(call.getString("key"), "key");
            JSONObject value = call.getObject("value");
            if (value == null) throw new IllegalArgumentException("value is required");
            database.kvPut(store, key, value);
            JSObject result = new JSObject();
            result.put("saved", true);
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Could not save local workspace data: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void kvDelete(PluginCall call) {
        try {
            database.kvDelete(
                    required(call.getString("storeName"), "storeName"),
                    required(call.getString("key"), "key")
            );
            JSObject result = new JSObject();
            result.put("saved", true);
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Could not delete local workspace data: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void kvList(PluginCall call) {
        try {
            JSObject result = new JSObject();
            result.put("items", database.kvList(required(call.getString("storeName"), "storeName")));
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Could not list local workspace data: " + error.getMessage(), error);
        }
    }

    private static String required(String value, String field) {
        if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException(field + " is required");
        return value.trim();
    }

    private static final class LocalDatabase extends SQLiteOpenHelper {
        private static final String DB_NAME = "revelacode_offline.db";
        private static final int DB_VERSION = 4;
        private static final String KEY_ALIAS = "RevelaCodeOfflineDataV1";

        LocalDatabase(Context context) {
            super(context, DB_NAME, null, DB_VERSION);
            setWriteAheadLoggingEnabled(true);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            createMutableTable(db, "users");
            createMutableTable(db, "students");
            createMutableTable(db, "crops");
            createMutableTable(db, "products");
            createMutableTable(db, "records");
            createAppendTable(db, "fees");
            createAppendTable(db, "inventory");
            createAppendTable(db, "transactions");
            createAppendTable(db, "attendance");
            createAppendTable(db, "assessments");
            createAppendTable(db, "soil_tests");
            createAppendTable(db, "activities");
            createAppendTable(db, "harvests");
            db.execSQL("CREATE TABLE sync_queue (" +
                    "event_id TEXT PRIMARY KEY, scope TEXT NOT NULL, module TEXT NOT NULL, " +
                    "entity TEXT NOT NULL, operation TEXT NOT NULL, record_id TEXT, business_id TEXT, " +
                    "device_id TEXT NOT NULL, version INTEGER NOT NULL, updated_at TEXT NOT NULL, " +
                    "payload_enc TEXT NOT NULL, status TEXT NOT NULL DEFAULT 'pending', " +
                    "attempts INTEGER NOT NULL DEFAULT 0, last_error TEXT, created_at TEXT NOT NULL)");
            db.execSQL("CREATE INDEX idx_sync_queue_scope_status_created ON sync_queue(scope,status,created_at)");
            db.execSQL("CREATE TABLE record_history (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, scope TEXT NOT NULL, module TEXT NOT NULL, " +
                    "entity TEXT NOT NULL, record_id TEXT NOT NULL, payload_enc TEXT NOT NULL, " +
                    "version INTEGER NOT NULL, archived_at TEXT NOT NULL)");
            db.execSQL("CREATE INDEX idx_record_history_scope_entity_record ON record_history(scope,entity,record_id)");
            db.execSQL("CREATE TABLE offline_kv (" +
                    "store_name TEXT NOT NULL, row_key TEXT NOT NULL, value_enc TEXT NOT NULL, " +
                    "updated_at TEXT NOT NULL, PRIMARY KEY(store_name,row_key))");
            db.execSQL("CREATE TABLE secure_session (" +
                    "entry_key TEXT PRIMARY KEY, value_enc TEXT NOT NULL, updated_at TEXT NOT NULL)");
        }

        private void createMutableTable(SQLiteDatabase db, String table) {
            db.execSQL("CREATE TABLE " + table + " (" +
                    "scope TEXT NOT NULL, record_id TEXT NOT NULL, payload_enc TEXT NOT NULL, " +
                    "version INTEGER NOT NULL, updated_at TEXT NOT NULL, device_id TEXT NOT NULL, " +
                    "PRIMARY KEY(scope,record_id))");
            db.execSQL("CREATE INDEX idx_" + table + "_scope_updated ON " + table + "(scope,updated_at)");
        }

        private void createAppendTable(SQLiteDatabase db, String table) {
            db.execSQL("CREATE TABLE " + table + " (" +
                    "scope TEXT NOT NULL, event_id TEXT NOT NULL, record_id TEXT, " +
                    "payload_enc TEXT NOT NULL, created_at TEXT NOT NULL, device_id TEXT NOT NULL, " +
                    "PRIMARY KEY(scope,event_id))");
            db.execSQL("CREATE INDEX idx_" + table + "_scope_created ON " + table + "(scope,created_at)");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            // Forward-only migrations preserve queued events across app upgrades.
            if (oldVersion < 2) {
                db.execSQL("ALTER TABLE sync_queue ADD COLUMN business_id TEXT");
            }
            if (oldVersion < 3) {
                db.execSQL("CREATE TABLE secure_session (entry_key TEXT PRIMARY KEY, value_enc TEXT NOT NULL, updated_at TEXT NOT NULL)");
            }
            if (oldVersion < 4) {
                createMutableTable(db, "products");
                createAppendTable(db, "attendance");
                createAppendTable(db, "assessments");
                createAppendTable(db, "soil_tests");
                createAppendTable(db, "activities");
                createAppendTable(db, "harvests");
            }
        }

        synchronized void saveRecord(JSONObject event) throws Exception {
            String scope = required(event.optString("scope"), "scope");
            String eventId = required(event.optString("event_id"), "event_id");
            String module = required(event.optString("module"), "module");
            String entity = required(event.optString("entity"), "entity");
            String operation = required(event.optString("operation", "create"), "operation");
            String recordId = event.optString("record_id", eventId);
            String businessId = event.optString("business_id", "");
            String deviceId = required(event.optString("device_id"), "device_id");
            String syncStatus = event.optString("sync_status", "pending");
            if (!Arrays.asList("pending", "reconciliation_required").contains(syncStatus)) {
                throw new IllegalArgumentException("unsupported initial sync status");
            }
            String updatedAt = event.optString("updated_at", "");
            int version = Math.max(1, event.optInt("version", 1));
            JSONObject record = event.optJSONObject("record");
            if (record == null) throw new IllegalArgumentException("record must be a JSON object");
            if (!Arrays.asList("create", "append", "adjust", "update").contains(operation)) {
                throw new IllegalArgumentException("unsupported offline operation");
            }

            String table = tableFor(entity);
            boolean appendOnly = Arrays.asList("fees", "inventory", "transactions", "attendance", "assessments", "soil_tests", "activities", "harvests").contains(table);
            if (appendOnly && "update".equals(operation)) {
                throw new IllegalArgumentException("financial records are append-only");
            }
            String encrypted = encrypt(record.toString());
            String timestamp = updatedAt.isEmpty() ? java.time.Instant.now().toString() : updatedAt;
            SQLiteDatabase db = getWritableDatabase();
            db.beginTransaction();
            try {
                if (appendOnly) {
                    ContentValues row = new ContentValues();
                    row.put("scope", scope);
                    row.put("event_id", eventId);
                    row.put("record_id", recordId);
                    row.put("payload_enc", encrypted);
                    row.put("created_at", timestamp);
                    row.put("device_id", deviceId);
                    db.insertOrThrow(table, null, row);
                } else {
                    int currentVersion = -1;
                    String previousPayload = null;
                    try (Cursor cursor = db.rawQuery(
                            "SELECT version,payload_enc FROM " + table + " WHERE scope=? AND record_id=?",
                            new String[]{scope, recordId})) {
                        if (cursor.moveToFirst()) {
                            currentVersion = cursor.getInt(0);
                            previousPayload = cursor.getString(1);
                        }
                    }
                    if (currentVersion >= 0 && version > currentVersion && previousPayload != null) {
                        ContentValues history = new ContentValues();
                        history.put("scope", scope);
                        history.put("module", module);
                        history.put("entity", entity);
                        history.put("record_id", recordId);
                        history.put("payload_enc", previousPayload);
                        history.put("version", currentVersion);
                        history.put("archived_at", java.time.Instant.now().toString());
                        db.insertOrThrow("record_history", null, history);
                    }
                    if (currentVersion < 0 || version >= currentVersion) {
                        ContentValues row = new ContentValues();
                        row.put("scope", scope);
                        row.put("record_id", recordId);
                        row.put("payload_enc", encrypted);
                        row.put("version", version);
                        row.put("updated_at", timestamp);
                        row.put("device_id", deviceId);
                        db.insertWithOnConflict(table, null, row, SQLiteDatabase.CONFLICT_REPLACE);
                    }
                }

                ContentValues queued = new ContentValues();
                queued.put("event_id", eventId);
                queued.put("scope", scope);
                queued.put("module", module);
                queued.put("entity", entity);
                queued.put("operation", operation);
                queued.put("record_id", recordId);
                queued.put("business_id", businessId);
                queued.put("device_id", deviceId);
                queued.put("version", version);
                queued.put("updated_at", timestamp);
                queued.put("payload_enc", encrypted);
                queued.put("status", syncStatus);
                queued.put("attempts", 0);
                queued.put("created_at", java.time.Instant.now().toString());
                db.insertOrThrow("sync_queue", null, queued);
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        }

        synchronized JSArray pendingBatch(String scope, int limit) throws Exception {
            JSArray rows = new JSArray();
            try (Cursor cursor = getReadableDatabase().rawQuery(
                    "SELECT event_id,module,entity,operation,record_id,business_id,device_id,version,updated_at,payload_enc " +
                            "FROM sync_queue WHERE scope=? AND status='pending' ORDER BY created_at ASC LIMIT ?",
                    new String[]{scope, String.valueOf(limit)})) {
                while (cursor.moveToNext()) {
                    JSObject item = new JSObject();
                    item.put("event_id", cursor.getString(0));
                    item.put("module", cursor.getString(1));
                    item.put("entity", cursor.getString(2));
                    item.put("operation", cursor.getString(3));
                    item.put("record_id", cursor.getString(4));
                    item.put("business_id", cursor.getString(5));
                    item.put("device_id", cursor.getString(6));
                    item.put("version", cursor.getInt(7));
                    item.put("updated_at", cursor.getString(8));
                    item.put("record", new JSObject(decrypt(cursor.getString(9))));
                    rows.put(item);
                }
            }
            return rows;
        }

        synchronized String secureSessionGet(String key) throws Exception {
            try (Cursor cursor = getReadableDatabase().rawQuery(
                    "SELECT value_enc FROM secure_session WHERE entry_key=?",
                    new String[]{key})) {
                if (!cursor.moveToFirst()) return "";
                return decrypt(cursor.getString(0));
            }
        }

        synchronized void secureSessionSet(String key, String value) throws Exception {
            ContentValues row = new ContentValues();
            row.put("entry_key", key);
            row.put("value_enc", encrypt(value));
            row.put("updated_at", java.time.Instant.now().toString());
            getWritableDatabase().insertWithOnConflict(
                    "secure_session", null, row, SQLiteDatabase.CONFLICT_REPLACE
            );
        }

        synchronized void secureSessionDelete(String key) {
            getWritableDatabase().delete("secure_session", "entry_key=?", new String[]{key});
        }

        synchronized JSArray reconciliationList(String scope, int limit) {
            JSArray rows = new JSArray();
            try (Cursor cursor = getReadableDatabase().rawQuery(
                    "SELECT event_id,module,entity,record_id,created_at,last_error FROM sync_queue WHERE scope=? AND status='reconciliation_required' ORDER BY created_at ASC LIMIT ?",
                    new String[]{scope, String.valueOf(limit)})) {
                while (cursor.moveToNext()) {
                    JSObject item = new JSObject();
                    item.put("event_id", cursor.getString(0));
                    item.put("module", cursor.getString(1));
                    item.put("entity", cursor.getString(2));
                    item.put("record_id", cursor.getString(3));
                    item.put("created_at", cursor.getString(4));
                    item.put("last_error", cursor.getString(5));
                    rows.put(item);
                }
            }
            return rows;
        }

        synchronized boolean approveReconciliation(String scope, String eventId) {
            ContentValues values = new ContentValues();
            values.put("status", "pending");
            values.put("last_error", "");
            int changed = getWritableDatabase().update(
                    "sync_queue",
                    values,
                    "scope=? AND event_id=? AND status='reconciliation_required'",
                    new String[]{scope, eventId}
            );
            return changed == 1;
        }

        synchronized int pendingCount(String scope) {
            try (Cursor cursor = getReadableDatabase().rawQuery(
                    "SELECT COUNT(*) FROM sync_queue WHERE scope=? AND status='pending'",
                    new String[]{scope})) {
                return cursor.moveToFirst() ? cursor.getInt(0) : 0;
            }
        }

        synchronized void acknowledge(String scope, JSArray ids) throws Exception {
            if (ids == null) return;
            SQLiteDatabase db = getWritableDatabase();
            db.beginTransaction();
            try {
                for (int i = 0; i < ids.length(); i++) {
                    String id = ids.getString(i);
                    ContentValues values = new ContentValues();
                    values.put("status", "synced");
                    values.put("last_error", "");
                    db.update("sync_queue", values, "scope=? AND event_id=?", new String[]{scope, id});
                }
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        }

        synchronized void fail(String scope, JSArray failed) throws Exception {
            if (failed == null) return;
            SQLiteDatabase db = getWritableDatabase();
            db.beginTransaction();
            try {
                for (int i = 0; i < failed.length(); i++) {
                    JSONObject item = failed.getJSONObject(i);
                    ContentValues values = new ContentValues();
                    values.put("status", "failed");
                    values.put("last_error", item.optString("message", "Server rejected this event."));
                    db.execSQL(
                            "UPDATE sync_queue SET status='failed', attempts=attempts+1, last_error=? WHERE scope=? AND event_id=?",
                            new Object[]{values.getAsString("last_error"), scope, item.optString("event_id")}
                    );
                }
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        }

        synchronized JSArray listRecords(String scope, String entity, int limit) throws Exception {
            String table = tableFor(entity);
            JSArray rows = new JSArray();
            boolean appendOnly = Arrays.asList("fees", "inventory", "transactions", "attendance", "assessments", "soil_tests", "activities", "harvests").contains(table);
            String sql = appendOnly
                    ? "SELECT event_id,record_id,payload_enc,created_at,device_id FROM " + table + " WHERE scope=? ORDER BY created_at DESC LIMIT ?"
                    : "SELECT record_id,payload_enc,updated_at,device_id,version FROM " + table + " WHERE scope=? ORDER BY updated_at DESC LIMIT ?";
            try (Cursor cursor = getReadableDatabase().rawQuery(sql, new String[]{scope, String.valueOf(limit)})) {
                while (cursor.moveToNext()) {
                    JSObject item = new JSObject();
                    if (appendOnly) {
                        item.put("event_id", cursor.getString(0));
                        item.put("record_id", cursor.getString(1));
                        item.put("record", new JSObject(decrypt(cursor.getString(2))));
                        item.put("updated_at", cursor.getString(3));
                        item.put("device_id", cursor.getString(4));
                    } else {
                        item.put("record_id", cursor.getString(0));
                        item.put("record", new JSObject(decrypt(cursor.getString(1))));
                        item.put("updated_at", cursor.getString(2));
                        item.put("device_id", cursor.getString(3));
                        item.put("version", cursor.getInt(4));
                    }
                    rows.put(item);
                }
            }
            return rows;
        }

        synchronized JSONObject kvGet(String store, String key) throws Exception {
            try (Cursor cursor = getReadableDatabase().rawQuery(
                    "SELECT value_enc FROM offline_kv WHERE store_name=? AND row_key=?",
                    new String[]{store, key})) {
                if (!cursor.moveToFirst()) return null;
                return new JSONObject(decrypt(cursor.getString(0)));
            }
        }

        synchronized void kvPut(String store, String key, JSONObject value) throws Exception {
            ContentValues row = new ContentValues();
            row.put("store_name", store);
            row.put("row_key", key);
            row.put("value_enc", encrypt(value.toString()));
            row.put("updated_at", java.time.Instant.now().toString());
            getWritableDatabase().insertWithOnConflict("offline_kv", null, row, SQLiteDatabase.CONFLICT_REPLACE);
        }

        synchronized void kvDelete(String store, String key) {
            getWritableDatabase().delete("offline_kv", "store_name=? AND row_key=?", new String[]{store, key});
        }

        synchronized JSArray kvList(String store) throws Exception {
            JSArray rows = new JSArray();
            try (Cursor cursor = getReadableDatabase().rawQuery(
                    "SELECT row_key,value_enc FROM offline_kv WHERE store_name=? ORDER BY updated_at DESC",
                    new String[]{store})) {
                while (cursor.moveToNext()) {
                    JSONObject value = new JSONObject(decrypt(cursor.getString(1)));
                    if (!value.has("key")) value.put("key", cursor.getString(0));
                    rows.put(new JSObject(value.toString()));
                }
            }
            return rows;
        }

        private String tableFor(String entity) {
            switch (entity) {
                case "user":
                case "profile": return "users";
                case "student": return "students";
                case "fee": return "fees";
                case "inventory":
                case "inventory_movement": return "inventory";
                case "sale":
                case "expense":
                case "transaction": return "transactions";
                case "crop": return "crops";
                case "product": return "products";
                case "attendance": return "attendance";
                case "assessment": return "assessments";
                case "soil_test": return "soil_tests";
                case "activity": return "activities";
                case "harvest": return "harvests";
                default: return "records";
            }
        }

        private SecretKey getKey() throws Exception {
            KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
            keyStore.load(null);
            if (keyStore.containsAlias(KEY_ALIAS)) {
                return ((SecretKey) keyStore.getKey(KEY_ALIAS, null));
            }
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .setKeySize(256)
                    .build());
            return generator.generateKey();
        }

        private String encrypt(String plainText) throws Exception {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, getKey());
            byte[] iv = cipher.getIV();
            byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            ByteBuffer buffer = ByteBuffer.allocate(1 + iv.length + encrypted.length);
            buffer.put((byte) iv.length);
            buffer.put(iv);
            buffer.put(encrypted);
            return Base64.encodeToString(buffer.array(), Base64.NO_WRAP);
        }

        private String decrypt(String encoded) throws Exception {
            byte[] value = Base64.decode(encoded, Base64.NO_WRAP);
            ByteBuffer buffer = ByteBuffer.wrap(value);
            int ivLength = buffer.get() & 0xff;
            if (ivLength < 12 || ivLength > 16) throw new IllegalStateException("Invalid encrypted payload.");
            byte[] iv = new byte[ivLength];
            buffer.get(iv);
            byte[] encrypted = new byte[buffer.remaining()];
            buffer.get(encrypted);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, getKey(), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        }
    }
}
