package com.zenvex.online.game

import com.zenvex.online.net.Supa
import com.zenvex.online.ui.Toaster

/**
 * Klan deposuna yatırma (takastaki emanet yöntemi): eşya önce çantadan düşülür, düşülmüş kayıt imzalı olarak
 * zx_clan_deposit2'ye gider; sunucu eşyanın eski kayıtta olup yenisinden çıktığını doğrulayıp ikisini tek işlemde yazar.
 * Reddedilirse eşya çantaya geri konur, yani hiçbir durumda eşya kaybolmaz ya da çoğalmaz.
 */
object Depot {
    private var busy = false

    /** [slot] ≥ 0: tekil ekipman (tam o yuva), −1: yığından [n] adet; altın için item = "coin". */
    fun put(item: String, n: Int, slot: Int = -1, done: (Boolean) -> Unit) {
        if (busy) return
        val r = if (slot >= 0) GameSession.cmdNoSave("trade_take", "id" to item, "n" to 1, "slot" to slot)
            else GameSession.cmdNoSave("trade_take", "id" to item, "n" to n)
        if (!r.ok) { Toaster.show(r.msg, false); done(false); return }
        val dur = r.msg.toIntOrNull() ?: 1000
        busy = true
        val snap = GameSession.snapshot()
        val args = Session.signedSave(snap.level, snap.data, snap.kills, snap.xp).put("p_item", item).put("p_n", n)
        fun ok() { busy = false; GameSession.save(cloud = true); done(true) }
        fun fail(e: Throwable) {
            busy = false
            GameSession.cmdNoSave("trade_give", "id" to item, "n" to n, "dur" to dur)
            GameSession.save(cloud = true)
            Toaster.show(Session.friendly(e.message ?: "Depoya bırakılamadı"), false)
            done(false)
        }
        Supa.rpc("zx_clan_deposit2", args) { res ->
            res.onSuccess { ok() }.onFailure { e ->
                // sunucu henüz güncellenmediyse eski yol
                if ((e.message ?: "").contains("PGRST202") || (e.message ?: "").contains("zx_clan_deposit2"))
                    Supa.rpc("zx_clan_deposit", Account.authJson().put("p_item", item).put("p_n", n)) { r2 -> r2.onSuccess { ok() }.onFailure { fail(it) } }
                else fail(e)
            }
        }
    }
}
