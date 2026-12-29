package app.vivy.android

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream

internal object SeedTransport {
    private fun local(uri:Uri) {
        require(uri.scheme=="content" && uri.authority in setOf("com.android.externalstorage.documents","com.android.providers.downloads.documents"))
    }
    suspend fun save(context:Context,uri:Uri,s:JSONObject,p:JSONObject,l:JSONObject,pass:String) =
        withContext(Dispatchers.IO) {
            local(uri)
            val bytes=Heartseed.pack(s,p,l,pass)
            requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).use{it.write(bytes)}
            check(read(context,uri).contentEquals(bytes))
        }
    private fun read(context:Context,uri:Uri):ByteArray {
        local(uri)
        return requireNotNull(context.contentResolver.openInputStream(uri)).use { stream ->
            val out=ByteArrayOutputStream()
            val buf=ByteArray(256)
            while(true) {
                val n=stream.read(buf)
                if(n<0) break
                require(n>0 && out.size()+n<=Heartseed.MAX_BYTES)
                out.write(buf,0,n)
            }
            out.toByteArray()
        }
    }
    suspend fun open(context:Context,uri:Uri) = withContext(Dispatchers.IO) {
        val bytes=read(context,uri)
        val name=runCatching {
            context.contentResolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use{
                if(it.moveToFirst())it.getString(0) else null
            }
        }.getOrNull().orEmpty().filterNot{it.isISOControl() || it.category==CharCategory.FORMAT}.take(100)
        name to bytes
    }
    suspend fun unlock(bytes:ByteArray,pass:String) = withContext(Dispatchers.IO) {
        Heartseed.unpack(bytes,pass)
    }
}
