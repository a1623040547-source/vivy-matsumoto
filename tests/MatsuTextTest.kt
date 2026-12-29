package app.vivy.android

fun main(){
    val entries=MatsuText.values()
    check(entries.map{it.key}.distinct().size==entries.size)
    for(label in entries){
        check(label.key.matches(Regex("matsumoto[.][a-z_]+")))
        check(label()==label.english && label().isNotBlank() && label(true).isNotBlank())
        check(label().none{it.code in 0x4e00..0x9fff})
        check(label().contains("%s")==label(true).contains("%s"))
    }
    check(MatsuText.restore_target(false,"文集")=="Restore to 文集")
    check(MatsuText.send()=="Send" && MatsuText.send(true)=="发送")
    println("Checked ${entries.size} stable keys, English defaults and overlay arguments")
}
