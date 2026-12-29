package app.vivy.android

import android.content.SharedPreferences

internal object RoomHandoff {
        // Only the selected legacy room may move, together with its order identity.
        // Do not combine old transcripts or import another chat's draft.
        fun deviceKey(prefs:SharedPreferences,legacy:String):String=synchronized(prefs){
            val key="conversation.device"
            if(!prefs.contains(key)){
                val editor=prefs.edit().putString(key,"[]")
                for((from,to) in listOf(legacy to key,"$legacy.draft" to "$key.draft","orders.room.$legacy" to "orders.room.$key"))
                    prefs.getString(from,null)?.let{editor.putString(to,it).remove(from)}
                check(editor.commit())
            }
            key
        }
    }
