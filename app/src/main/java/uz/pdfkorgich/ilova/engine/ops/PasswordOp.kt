package uz.pdfkorgich.ilova.engine.ops

import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import java.io.File

/**
 * [remove] = `false` — [newPassword] bilan himoya qö'yiladi; `true` — kirişdagi parol olib taşlanadi
 * (kiriş paroli [OpFile.password] da). Parol hiç qaçon matnga çiqarilmasin: [toString] uni yaşiradi.
 */
data class PasswordParams(val remove: Boolean, val newPassword: String = "", val strong: Boolean = false) {
    override fun toString(): String = "PasswordParams(remove=$remove, strong=$strong)"
}

/**
 * Parol qö'yiş / olib taşlaş. Qö'yiş: standart AES-128, [PasswordParams.strong] bölsa AES-256 (eski körgiçlar oça olmasligi
 * mümkin, şuning uçun standart emas, tanlov); owner paroli user paroli bilan bir xil (kiçik ilova uçun eng soddasi:
 * parolni bilgan kişi hamma ruxsatga ega — chop etiş, nusxalaş, tahrirlaş). Olib taşlaş: parolni bilgan kişi uçun
 * himoyasiz nusxa.
 */
object PasswordOp : PdfOp<PasswordParams> {

    override fun run(
        inputs: List<OpFile>,
        params: PasswordParams,
        outDir: File,
        ctx: OpContext,
        progress: ProgressSink,
    ): OpOutput {
        val input = inputs.singleOrNull() ?: throw OpFail.BadInput("Parol uçun bitta PDF kerak")
        progress.step(0, 1)
        progress.check()
        return if (params.remove) removePassword(input, outDir, ctx, progress) else setPassword(input, params, outDir, ctx, progress)
    }

    private fun removePassword(input: OpFile, outDir: File, ctx: OpContext, progress: ProgressSink): OpOutput {
        val dst = OpFiles.uniqueIn(outDir, OpFiles.outName(input.label, "parolsiz", "pdf"))
        OpFiles.open(input, ctx.tmpDir).use { doc ->
            if (!doc.isEncrypted) throw OpFail.BadInput("Bu faylda parol yöq")
            progress.check()
            OpFiles.save(doc, dst)
        }
        progress.step(1, 1)
        return OpOutput(listOf(dst), "Yangi fayl parolsiz: uni kim oçsa, köra oladi.")
    }

    private fun setPassword(
        input: OpFile,
        params: PasswordParams,
        outDir: File,
        ctx: OpContext,
        progress: ProgressSink,
    ): OpOutput {
        if (params.newPassword.isEmpty()) throw OpFail.BadInput("Parol boş bölmasin")
        val dst = OpFiles.uniqueIn(outDir, OpFiles.outName(input.label, "parolli", "pdf"))

        // Kiriş parolli bölsa, avval himoyasiz vaqtinçalik nusxa olinadi (eski himoya yangisiga aralaşmasin).
        var source = input.file
        var plain: File? = null
        try {
            OpFiles.open(input, ctx.tmpDir).use { doc ->
                if (doc.isEncrypted) {
                    val copy = File.createTempFile("plain", ".pdf", ctx.tmpDir)
                    plain = copy
                    OpFiles.save(doc, copy)
                    source = copy
                }
            }
            progress.check()
            OpFiles.loadDoc(source, null, ctx.tmpDir).use { doc ->
                val perm = AccessPermission()
                perm.setCanPrint(true)
                perm.setCanExtractContent(true)
                val policy = StandardProtectionPolicy(params.newPassword, params.newPassword, perm)
                policy.setEncryptionKeyLength(if (params.strong) 256 else 128)
                policy.setPreferAES(true)
                doc.protect(policy)
                progress.check()
                // OpFiles.save emas: u himoyani olib taşlaydi.
                doc.save(dst)
            }
        } finally {
            plain?.delete()
        }
        progress.step(1, 1)
        return OpOutput(listOf(dst), "Asl fayl parolsiz qoldi: kerak bölmasa, özingiz öçiring.")
    }
}
