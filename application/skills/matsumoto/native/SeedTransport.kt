package app.vivy.android

import android.content.Context
import android.net.Uri
import android.content.ContentValues
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import kotlinx.coroutines.ensureActive
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream

internal object SeedTransport {
    private fun local(uri:Uri) {
        require(uri.scheme=="content" && uri.authority in setOf("com.android.externalstorage.documents","com.android.providers.downloads.documents"))
    }
    // Publish only verified bytes. Pending downloads remain private and expire if Android kills us.
    suspend fun save(context:Context,tree:Uri?,s:JSONObject,p:JSONObject,l:JSONObject,pass:String) =
        withContext(Dispatchers.IO) {
            val bytes=Heartseed.pack(s,p,l,pass)
            val name="Matsumoto-"+UUID.randomUUID().toString().take(8)+".heartseed"
            val resolver=context.contentResolver
            ensureActive()
            val uri=if(Build.VERSION.SDK_INT>=29){
                check(tree==null)
                requireNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply{
                    put(MediaStore.MediaColumns.DISPLAY_NAME,name)
                    put(MediaStore.MediaColumns.MIME_TYPE,"application/octet-stream")
                    put(MediaStore.MediaColumns.RELATIVE_PATH,"Download/Matsumoto/")
                    put(MediaStore.MediaColumns.IS_PENDING,1)
                }))
            }else{
                val dir=requireNotNull(tree)
                local(dir)
                val parent=DocumentsContract.buildDocumentUriUsingTree(dir,DocumentsContract.getTreeDocumentId(dir))
                requireNotNull(DocumentsContract.createDocument(resolver,parent,"application/octet-stream",name+".part"))
            }
            try{
                requireNotNull(resolver.openOutputStream(uri,"wt")).use{it.write(bytes)}
                check(read(context,uri).contentEquals(bytes))
                ensureActive()
                if(Build.VERSION.SDK_INT>=29){
                    check(resolver.update(uri,ContentValues().apply{put(MediaStore.MediaColumns.IS_PENDING,0)},null,null)==1)
                }else requireNotNull(DocumentsContract.renameDocument(resolver,uri,name))
                name
            }catch(e:Exception){
                runCatching{
                    if(Build.VERSION.SDK_INT>=29)resolver.delete(uri,null,null)
                    else DocumentsContract.deleteDocument(resolver,uri)
                }
                throw e
            }
        }
    private fun read(context:Context,uri:Uri):ByteArray {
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
        local(uri)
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
