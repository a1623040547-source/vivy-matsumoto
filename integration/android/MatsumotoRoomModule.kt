package app.vivy.android

internal class MatsumotoRoomModule(private val base:MatsumotoModule=MatsumotoModule()):
    SkillModule by base, SkillPages by base, SideRoom by MatsumotoRoom
