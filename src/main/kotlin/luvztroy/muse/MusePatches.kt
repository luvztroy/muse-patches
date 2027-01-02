package luvztroy.muse

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.Match
import app.morphe.patcher.PackageMetadata
import app.morphe.patcher.anyInstruction
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.*
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstructions
import app.morphe.patcher.string
import app.morphe.patcher.util.matchSingle
import app.morphe.patcher.util.registersUsed
import app.morphe.patcher.util.returnEarly
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import app.morphe.patcher.util.proxy.mutableTypes.encodedValue.MutableEncodedValue.Companion.toMutable
import app.morphe.patcher.resource.ResourceType
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.Opcodes
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction30t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.value.StringEncodedValue
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import com.android.tools.smali.dexlib2.immutable.value.ImmutableStringEncodedValue
import org.w3c.dom.Element

private const val ORIGINAL = "com.facebook.aura"
private const val DEFAULT_PACKAGE = "com.facebook.aura.mcdebug"
private const val DEFAULT_APP_NAME = "Muse"
private val packageNameOption = stringOption(
    key = "packageName", default = DEFAULT_PACKAGE, title = "Package name",
    description = "Unique app ID, different from com.facebook.aura.",
    required = true,
    validator = { value -> value != null && value != ORIGINAL && value.length <= 160 &&
        Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+").matches(value) }
)
private val appNameOption = stringOption(
    key = "appName", default = DEFAULT_APP_NAME, title = "App name",
    description = "Name shown in the launcher and share menu.",
    required = true,
    validator = { value -> value != null && value.isNotBlank() && value.length <= 80 &&
        value == value.trim() && value.none { it.code < 32 || it.code == 127 } }
)
private val clonePackage get() = packageNameOption.value!!
private val cloneAppName get() = appNameOption.value!!
private const val ANDROID = "http://schemas.android.com/apk/res/android"
private object Assets
private fun asset(path: String) = Assets::class.java.classLoader!!.getResourceAsStream("muse/$path")
    ?: throw PatchException("Missing bundle resource: $path")
private val identityKeys by lazy {
    asset("identity-map.tsv").bufferedReader().useLines { lines ->
        lines.filter { it.isNotBlank() }.map { it.substringBefore('\t') }.toSet()
    }
}
private fun identity(value: String?): String? =
    if (value in identityKeys) clonePackage + value!!.removePrefix(ORIGINAL) else null
private fun Method.id() = name + "(" + parameterTypes.joinToString("") + ")" + returnType
private fun requireInput(metadata: PackageMetadata) {
    if (metadata.packageName != ORIGINAL ||
        metadata.versionName != "21.0.0.30.138" ||
        metadata.versionCode != "1062601843") {
        throw PatchException("Requires Muse 21.0.0.30.138 (1062601843).")
    }
}
private val museCompatibility = Compatibility(
    packageName = ORIGINAL, name = "Muse", apkFileType = ApkFileType.APK_REQUIRED,
    targets = listOf(
        AppTarget(version = "21.0.0.30.138", versionCode = 1062601843, minSdk = 29)
    )
)

// Fingerprints: stable signatures, strings and framework references only.
// Obfuscated class/method names are never declared.
private object ServiceTrustFingerprint : Fingerprint(
    returnType = "Z",
    parameters = listOf("Landroid/content/Context;", "Ljava/lang/String;"),
    isStatic = true,
    strings = listOf("com.facebook.services", "com.facebook.services.dev")
)
private object TrustCheckFingerprint : Fingerprint(
    returnType = "Z",
    parameters = listOf("Landroid/content/Context;", "I", "I"),
    isStatic = true
)
private object ProviderTrustFingerprint : Fingerprint(
    returnType = "Landroid/content/ContentProviderClient;",
    parameters = listOf("Landroid/content/Context;", "Landroid/net/Uri;"),
    filters = listOf(
        methodCall(
            definingClass = "Landroid/content/ContentResolver;",
            name = "acquireUnstableContentProviderClient"
        )
    )
)
private object BroadcastTrustAFingerprint : Fingerprint(
    returnType = "Z",
    parameters = listOf(
        "Landroid/content/Context;",
        "Landroid/content/pm/ApplicationInfo;",
        "Landroid/content/pm/ApplicationInfo;",
        "L"
    ),
    isStatic = true,
    custom = { method, classDef -> method.parameterTypes[3].toString() == classDef.type }
)
private object BroadcastTrustBFingerprint : Fingerprint(
    returnType = "Z",
    parameters = listOf(
        "Landroid/content/Context;",
        "Landroid/content/pm/ApplicationInfo;",
        "L"
    ),
    isStatic = true,
    custom = { method, classDef -> method.parameterTypes[2].toString() == classDef.type }
)
private object AtomicTrustFingerprint : Fingerprint(
    superclass = "Landroid/content/ContentProvider;",
    returnType = "Z",
    parameters = listOf("Landroid/content/Context;", "L"),
    isStatic = true,
    custom = { _, classDef ->
        classDef.fields.any { it.type == "Ljava/util/concurrent/atomic/AtomicBoolean;" }
    }
)
private object GateFingerprint : Fingerprint(
    returnType = "Ljava/util/ArrayList;",
    parameters = listOf(
        "Landroid/content/Context;",
        "Ljava/lang/String;",
        "Ljava/lang/String;",
        "Ljava/util/Set;",
        "L"
    ),
    filters = listOf(
        anyInstruction(
            string("permission_check"),
            methodCall(
                definingClass = "Landroid/os/BaseBundle;",
                name = "containsKey"
            )
        )
    )
)
// Muse 21 is heavily obfuscated: internal names are gone, so these
// fingerprints are structural (field sets, strings, signatures) except
// where a version-pinned long-press target has no stable surface.
private object McDebugFingerprint : Fingerprint(
    returnType = "Z",
    parameters = emptyList(),
    custom = { method, classDef ->
        val refs = method.implementation?.instructions?.mapNotNull { ref(it) } ?: emptyList()
        classDef.fields.count { it.type.startsWith("LX/") } > 50 &&
            refs.size == 4 &&
            refs[0].endsWith("->A00:LX/D6N;") &&
            refs[2].startsWith("${classDef.type}->") &&
            refs[3].contains("(Ljava/lang/Object;LX/959;)Z")
    }
)
private object OwnAppCallerFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("Landroid/content/Context;", "L", "L"),
    isStatic = true,
    strings = listOf("Missing required Caller Domains "),
    custom = { method, classDef -> method.parameterTypes[2].toString() == classDef.type }
)
private object WhatsAppFingerprint : Fingerprint(
    name = "invoke",
    returnType = "Ljava/lang/Object;",
    parameters = emptyList(),
    strings = listOf(
        "content://com.whatsapp.accesslibraryprovider.credentials.FamilyAppsCredentialsProvider"
    )
)
private object JsonMenuFingerprint : Fingerprint(
    name = "invoke",
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;"),
    custom = { _, classDef ->
        classDef.fields.map { it.name to it.type }.toSet() == setOf(
            "\$clearOverridesMenuItem" to "Ljava/lang/String;",
            "\$forceEmergencyPushMenuItem" to "Ljava/lang/String;",
            "\$forceRefreshMenuItem" to "Ljava/lang/String;",
            "\$onOpenOverlayConfigs" to "Lkotlin/jvm/functions/Function0;",
            "\$overlayConfigsMenuItem" to "Ljava/lang/String;"
        )
    }
)
private object JsonMenuItemFingerprint : Fingerprint(
    name = "invoke",
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/Object;"),
    custom = { _, classDef ->
        classDef.fields.map { it.name to it.type }.toSet() ==
            setOf("\$t" to "I") +
            (0..5).map { "A0$it" to "Ljava/lang/Object;" }.toSet() +
            (6..8).map { "A0$it" to "Ljava/lang/String;" }.toSet()
    }
)
private object ApplicationFingerprint : Fingerprint(
    definingClass = "Lcom/facebook/aura/app/AuraApplication;",
    name = "attachBaseContext",
    returnType = "V",
    parameters = listOf("Landroid/content/Context;")
)
private object Resolved {
    var mcDebug: Match? = null
    var serviceTrust: Match? = null
    var trustCheck: Match? = null
    var providerTrust: Match? = null
    var broadcastA: Match? = null
    var broadcastB: Match? = null
    var atomicTrust: Match? = null
    var ownAppCaller: Match? = null
    var gate: Match? = null
    var whatsApp: Match? = null
    var jsonMenu: Match? = null
    var jsonMenuItem: Match? = null
    var trustClassTypes: Set<String> = emptySet()
}

private fun BytecodePatchContext.method(type: String, id: String): MutableMethod =
    mutableClassDefBy(type).methods.singleOrNull { it.id() == id }
        ?: throw PatchException("Expected exactly one $type->$id; unsupported build")
private fun ref(instruction: Any): String? =
    ((instruction as? ReferenceInstruction)?.reference)?.toString()

private val validateMuse = bytecodePatch {
    execute {
        requireInput(packageMetadata)
        Resolved.mcDebug = McDebugFingerprint.matchSingle()
        Resolved.serviceTrust = ServiceTrustFingerprint.matchSingle()
        Resolved.jsonMenuItem = JsonMenuItemFingerprint.matchSingle()
        Resolved.jsonMenu = JsonMenuFingerprint.matchSingle()
        Resolved.trustCheck = TrustCheckFingerprint.matchSingle()
        Resolved.providerTrust = ProviderTrustFingerprint.matchSingle()
        Resolved.broadcastA = BroadcastTrustAFingerprint.matchSingle()
        Resolved.broadcastB = BroadcastTrustBFingerprint.matchSingle()
        Resolved.atomicTrust = AtomicTrustFingerprint.matchSingle()
        Resolved.ownAppCaller = OwnAppCallerFingerprint.matchSingle()
        Resolved.gate = GateFingerprint.matchSingle()
        Resolved.whatsApp = WhatsAppFingerprint.matchSingle()
        Resolved.trustClassTypes = setOf(
            Resolved.trustCheck!!.originalClassDef.type,
            Resolved.serviceTrust!!.originalClassDef.type,
            Resolved.providerTrust!!.originalClassDef.type,
            Resolved.broadcastA!!.originalClassDef.type,
            Resolved.broadcastB!!.originalClassDef.type,
            Resolved.atomicTrust!!.originalClassDef.type,
            Resolved.ownAppCaller!!.originalClassDef.type,
            Resolved.gate!!.originalClassDef.type
        )
        println(
            "Resolved trust targets: " +
                Resolved.trustClassTypes.sorted().joinToString(", ")
        )
    }
}

private fun Element.replaceIdentityAttributes() {
    for (i in 0 until attributes.length) {
        val attr = attributes.item(i)
        identity(attr.nodeValue)?.let { attr.nodeValue = it }
    }
}
private val cloneResources = resourcePatch {
    dependsOn(validateMuse)
    execute {
        requireInput(packageMetadata)
        document("AndroidManifest.xml").use { doc ->
            val manifest = doc.documentElement
            if (manifest.getAttribute("package") != ORIGINAL) throw PatchException("Input is already renamed")
            val nodes = doc.getElementsByTagName("*")
            for (i in 0 until nodes.length) (nodes.item(i) as Element).replaceIdentityAttributes()
            manifest.setAttribute("package", clonePackage)

            manifest.removeAttributeNS(ANDROID, "requiredSplitTypes")
            manifest.removeAttributeNS(ANDROID, "splitTypes")
            manifest.setAttributeNS(ANDROID, "android:isSplitRequired", "false")
            val app = doc.getElementsByTagName("application").item(0) as Element
            app.setAttributeNS(ANDROID, "android:label", cloneAppName)
            app.removeAttributeNS(ANDROID, "requiredSplitTypes")
            app.removeAttributeNS(ANDROID, "splitTypes")
            app.setAttributeNS(ANDROID, "android:isSplitRequired", "false")
            val metadata = doc.getElementsByTagName("meta-data")
            for (i in metadata.length - 1 downTo 0) {
                val node = metadata.item(i) as Element
                val name = node.getAttributeNS(ANDROID, "name")
                if (name.startsWith("com.android.stamp.") || name.startsWith("com.android.vending.splits") || name == "com.android.vending.derived.apk.id") {
                    node.parentNode.removeChild(node)
                }
            }
        }
        var accountTypes = 0
        decode("res/xml").filter { it.endsWith(".xml") }.forEach { path ->
            document(path).use { doc ->
                val nodes = doc.getElementsByTagName("*")
                for (i in 0 until nodes.length) {
                    val e = nodes.item(i) as Element
                    if (e.getAttributeNS(ANDROID, "accountType") == "$ORIGINAL.accesslibrary") accountTypes++
                    e.replaceIdentityAttributes()
                }
            }
        }
        if (accountTypes != 1) throw PatchException("Expected one account-authenticator, got $accountTypes")
        var labels = 0
        // Share-target label string ("Ask Muse") id on Muse 21.
        val labelId = 0x7f120001L
        decode("res/values*/strings.xml").forEach { path ->
            document(path).use { doc ->
                val strings = doc.getElementsByTagName("string")
                for (i in 0 until strings.length) {
                    val e = strings.item(i) as Element
                    if (resourceIds.getOrNull(ResourceType.STRING, e.getAttribute("name")) == labelId) {
                        e.textContent = cloneAppName
                        labels++
                    }
                }
            }
        }
        if (labels == 0) throw PatchException("Share-target label resource 0x${labelId.toString(16)} not found")
        listOf("stamp-cert-sha256", "META-INF/code_transparency_signed.jwt",
            "assets/dexopt/baseline.prof", "assets/dexopt/baseline.profm").forEach { delete(it) }
        println("Updated account type and $labels labels.")
    }
}

val museLocalTrust = buildMuseLocalTrust()

val museClone = bytecodePatch(
    name = "Clone",
    description = "Change package and app name; fix standalone install.",
    default = true
) {
    compatibleWith(museCompatibility)
    dependsOn(museLocalTrust)
    packageNameOption()
    appNameOption()
    dependsOn(cloneResources)
    execute {
        var strings = 0
        var fields = 0
        classDefForEach { cls ->
            if (cls.type !in Resolved.trustClassTypes) {
                cls.fields.forEach { field ->
                    val value = (field.initialValue as? StringEncodedValue)?.value
                    identity(value)?.let { replacement ->
                        mutableClassDefBy(cls.type).fields.single { it.name == field.name && it.type == field.type }
                            .setInitialValue(ImmutableStringEncodedValue(replacement).toMutable())
                        fields++
                    }
                }
                cls.methods.forEach { m ->
                    m.implementation?.instructions?.forEachIndexed { index, instruction ->
                        val value = ((instruction as? ReferenceInstruction)?.reference as? StringReference)?.string
                        identity(value)?.let { replacement ->
                            val reg = (instruction as OneRegisterInstruction).registerA
                            val newRef = ImmutableStringReference(replacement)
                            val newInstruction = if (instruction.opcode == Opcode.CONST_STRING_JUMBO)
                                BuilderInstruction31c(Opcode.CONST_STRING_JUMBO, reg, newRef)
                            else BuilderInstruction21c(Opcode.CONST_STRING, reg, newRef)
                            method(cls.type, m.id()).implementation!!.replaceInstruction(index, newInstruction)
                            strings++
                        }
                    }
                }
            }
        }
        if (fields != 0 || strings == 0) throw PatchException("Unexpected identity occurrences: $strings strings, $fields fields")
        println("Changed $strings identity strings and $fields fields.")
    }
}

// Transplant a framework-only template body onto a fingerprinted method.
private fun BytecodePatchContext.transplantBody(match: Match, templateName: String) {
    val templates = asset("templates.dex").buffered().use {
        DexBackedDexFile.fromInputStream(Opcodes.forApi(33), it)
    }
    val template = templates.classes.flatMap { it.methods }
        .singleOrNull { it.name == templateName }
        ?: throw PatchException("Missing template body: $templateName")
    val target = mutableClassDefBy(match.originalClassDef.type)
    val old = target.methods.singleOrNull { it.id() == match.originalMethod.id() }
        ?: throw PatchException("Missing method: ${match.originalClassDef.type}->${match.originalMethod.id()}")
    val patched = ImmutableMethod(old.definingClass, old.name, old.parameters, old.returnType,
        old.accessFlags, old.annotations, old.hiddenApiRestrictions, template.implementation).toMutable()
    target.methods.remove(old)
    target.methods.add(patched)
}

private fun BytecodePatchContext.classMethod(match: Match, predicate: (Method) -> Boolean): MutableMethod {
    val type = match.originalClassDef.type
    val candidates = mutableClassDefBy(type).methods.filter(predicate)
    return candidates.singleOrNull()
        ?: throw PatchException("Expected exactly one method in $type, got ${candidates.size}")
}

val museMcDebug = bytecodePatch(
    name = "Enable MC Debug",
    description = "Enable internal settings.",
    default = true
) {
    compatibleWith(museCompatibility)
    dependsOn(museClone)
    execute { Resolved.mcDebug!!.method.returnEarly(true) }
}

val museCrashClipboard = bytecodePatch(
    name = "Copy crash log",
    description = "Copies the crash log to the clipboard when the app crashes.",
    default = true
) {
    compatibleWith(museCompatibility)
    extendWith("muse/crashclipboard.dex")
    execute {
        requireInput(packageMetadata)
        val installRef = com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference(
            "Lluvztroy/muse/crash/CrashClipboard;", "install",
            listOf("Landroid/content/Context;"), "V")
        val attach = ApplicationFingerprint.matchSingle()
        val target = method(attach.originalClassDef.type, attach.originalMethod.id())
        val contextRegister = target.implementation!!.registerCount - 1
        target.implementation!!.addInstruction(0,
            com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc(
                Opcode.INVOKE_STATIC_RANGE, contextRegister, 1, installRef))
        println("Crash clipboard installed in AuraApplication.attachBaseContext.")
    }
}

// Sidebar collapse state: one holder class with three MutableState<Boolean>
// fields (collapsed flags for TABS, MORE and SIDE CHATS, default false =
// expanded), created with rememberSaveable in the drawer composition. The
// saved state dies with the drawer, so sections reset to expanded on
// reopen. Sticky sections restores each flag from SharedPreferences in the
// holder constructor and writes it back on every header toggle.
private fun BytecodePatchContext.applyStickySections() {
    val mutableState = "Landroidx/compose/runtime/MutableState;"
    val candidates = mutableListOf<String>()
    classDefForEach { cls ->
        val states = cls.fields.count { it.type == mutableState }
        val ctor3 = cls.methods.any {
            it.name == "<init>" &&
                it.parameterTypes.map { p -> p.toString() } == listOf("Z", "Z", "Z")
        }
        val ctor0 = cls.methods.any { it.name == "<init>" && it.parameterTypes.isEmpty() }
        if (states == 3 && ctor3 && ctor0) candidates += cls.type
    }
    val collapseType = candidates.singleOrNull()
        ?: throw PatchException("Collapse state class not unique: $candidates")
    fun collapseField(reference: String?): String? {
        if (reference == null || !reference.startsWith("$collapseType->")) return null
        if (!reference.endsWith(":$mutableState")) return null
        return reference.substringAfter("->").substringBefore(":")
    }
    // Section identity from the header title string resource read right
    // before the collapsed flag: Tabs, More and Side chats on 21.0.0.30.138.
    val sections = listOf(
        "Tabs" to 0x7f120b72,
        "More" to 0x7f120b52,
        "SideChats" to 0x7f120b67
    )
    val fieldBySection = mutableMapOf<String, String>()
    classDefForEach { cls ->
        cls.methods.forEach { m ->
            val instructions = m.implementation?.instructions?.toList() ?: return@forEach
            instructions.forEachIndexed { index, instruction ->
                val value = (instruction as? NarrowLiteralInstruction)?.narrowLiteral
                val section = sections.firstOrNull { it.second == value }?.first
                    ?: return@forEachIndexed
                val field = (index..minOf(index + 11, instructions.lastIndex))
                    .firstNotNullOfOrNull { collapseField(ref(instructions[it])) }
                    ?: return@forEachIndexed
                val previous = fieldBySection.put(section, field)
                if (previous != null && previous != field) throw PatchException(
                    "Section $section maps to both $previous and $field")
            }
        }
    }
    if (fieldBySection.size != sections.size ||
        fieldBySection.values.toSet().size != sections.size) {
        throw PatchException("Sidebar sections not resolved: $fieldBySection")
    }
    val sectionByField = fieldBySection.entries.associate { it.value to it.key }
    val helper = "Lluvztroy/muse/sticky/StickySections;"

    // Restore: constructor parameters are stored into the three fields in
    // order, so map each parameter to its section and seed it from prefs.
    val ctor = method(collapseType, "<init>(ZZZ)V")
    val storedFields = ctor.implementation!!.instructions.mapNotNull {
        if (it.opcode == Opcode.IPUT_OBJECT) collapseField(ref(it)) else null
    }
    if (storedFields.size != 3 || storedFields.toSet() != sectionByField.keys) {
        throw PatchException("Collapse constructor field order changed: $storedFields")
    }
    val restore = storedFields.mapIndexed { index, field ->
        val section = sectionByField.getValue(field)
        """
        invoke-static {p${index + 1}}, $helper->restore$section(Z)Z
        move-result p${index + 1}
        """.trimIndent()
    }.joinToString("\n")
    ctor.addInstructions(0, restore)

    // Save: each header toggle reads its flag, xors it and writes it back.
    // Exactly one such site exists per section; persist the new value there.
    data class Toggle(val type: String, val methodId: String, val index: Int,
                      val register: Int, val section: String)
    val toggles = mutableListOf<Toggle>()
    classDefForEach { cls ->
        cls.methods.forEach { m ->
            val instructions = m.implementation?.instructions?.toList() ?: return@forEach
            val fields = instructions.mapNotNull { collapseField(ref(it)) }.toSet()
            if (fields.size != 1) return@forEach
            val xors = instructions.indices.filter { index ->
                ref(instructions[index])?.endsWith("->A1Z($mutableState)Z") == true &&
                    instructions.getOrNull(index + 2)?.opcode == Opcode.XOR_INT_LIT8 &&
                    (instructions[index + 2] as? NarrowLiteralInstruction)?.narrowLiteral == 1
            }
            if (xors.size != 1) return@forEach
            val xorIndex = xors.single() + 2
            val register = (instructions[xorIndex] as TwoRegisterInstruction).registerA
            toggles += Toggle(cls.type, m.id(), xorIndex, register,
                sectionByField.getValue(fields.single()))
        }
    }
    if (toggles.size != sections.size ||
        toggles.map { it.section }.toSet().size != sections.size) {
        throw PatchException("Sidebar toggles not resolved: $toggles")
    }
    toggles.forEach { toggle ->
        method(toggle.type, toggle.methodId).addInstructions(toggle.index + 1, """
            invoke-static {v${toggle.register}}, $helper->save${toggle.section}(Z)V
        """.trimIndent())
    }

    val attach = ApplicationFingerprint.matchSingle()
    val target = method(attach.originalClassDef.type, attach.originalMethod.id())
    val contextRegister = target.implementation!!.registerCount - 1
    val installRef = com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference(
        helper, "install", listOf("Landroid/content/Context;"), "V")
    target.implementation!!.addInstruction(0,
        com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc(
            Opcode.INVOKE_STATIC_RANGE, contextRegister, 1, installRef))
    println("Sticky sections installed: $fieldBySection")
}

val museStickySections = bytecodePatch(
    name = "Sticky sections",
    description = "Sidebar sections stay expanded or collapsed until you " +
        "change them, even after restarting the app.",
    default = true
) {
    compatibleWith(museCompatibility)
    extendWith("muse/stickysections.dex")
    execute {
        requireInput(packageMetadata)
        applyStickySections()
    }
}

// Muse 21 OptionsMenu: the menu builder and click handler are merged
// lambdas (LX/0He / LX/1I7 in the stock build), so instead of replacing
// whole bodies, hook the item array and the item id read and delegate to
// JsonMenuHelper (jsonhelper group). Item ids 4/5: export/import.
private fun BytecodePatchContext.applyJson() {
    // FragmentActivity.onActivityResult is final on Muse 21, so hook
    // the inherited method itself: Android dispatches the picker result
    // here, the bridge ignores every request code except its own
    // export/import codes, and the original body still runs after it.
    method("Landroidx/fragment/app/FragmentActivity;",
        "onActivityResult(IILandroid/content/Intent;)V").addInstructions(0, """
        invoke-static {p0, p1, p2, p3}, Lcom/facebook/aura/settings/internal/mcdebug/AuraMCDebugJsonBridge;->onActivityResult(Landroid/app/Activity;IILandroid/content/Intent;)V
    """.trimIndent())
    val helper = "Lcom/facebook/aura/settings/internal/mcdebug/JsonMenuHelper;"
    val builder = Resolved.jsonMenu!!
    val builderMethod = method(builder.originalClassDef.type, builder.originalMethod.id())
    val builderImpl = builderMethod.implementation!!
    val arraySites = builderImpl.instructions.indices.filter { index ->
        builderImpl.instructions[index].opcode == Opcode.FILLED_NEW_ARRAY &&
            ref(builderImpl.instructions[index]) == "[LX/0Qm;"
    }
    if (arraySites.size != 2) throw PatchException(
        "Expected two menu item arrays, got ${arraySites.size}; unsupported build")
    val addItemsRef = com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference(
        helper, "addItems", listOf("[LX/0Qm;"), "[LX/0Qm;")
    // Higher index first so the lower site stays valid.
    for (site in arraySites.sortedDescending()) {
        val resultRegister = (builderImpl.instructions.getOrNull(site + 1)
            as? OneRegisterInstruction)?.registerA
            ?: throw PatchException("Menu item array result changed")
        builderImpl.addInstruction(site + 2,
            com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c(
                Opcode.INVOKE_STATIC, 1, resultRegister, 0, 0, 0, 0, addItemsRef))
        builderImpl.addInstruction(site + 3, BuilderInstruction11x(
            Opcode.MOVE_RESULT_OBJECT, resultRegister))
    }

    val click = Resolved.jsonMenuItem!!
    val clickMethod = method(click.originalClassDef.type, click.originalMethod.id())
    val clickImpl = clickMethod.implementation!!
    val idReads = clickImpl.instructions.indices.filter {
        ref(clickImpl.instructions[it]) == "LX/0Qm;->A01:I"
    }
    if (idReads.size != 1) throw PatchException(
        "Expected one menu item id read, got ${idReads.size}; unsupported build")
    val idRead = idReads.single()
    val idRegister = (clickImpl.instructions[idRead] as OneRegisterInstruction).registerA
    // v0 is dead here: it held the null-check constant and every later
    // branch overwrites it before reading.
    val contextField = com.android.tools.smali.dexlib2.immutable.reference.ImmutableFieldReference(
        click.originalClassDef.type, "A00", "Ljava/lang/Object;")
    val handleRef = com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference(
        helper, "handleClick", listOf("I", "Ljava/lang/Object;"), "Ljava/lang/Object;")
    val unitField = com.android.tools.smali.dexlib2.immutable.reference.ImmutableFieldReference(
        "Lkotlin/Unit;", "INSTANCE", "Lkotlin/Unit;")
    // invoke(Object)Object: regs=15, ins=2, so p0/this is v13 and the
    // menu item parameter p1 is v14. Reading A00 (the Context capture)
    // from v14 was the bundle 1.3.5 VerifyError.
    val thisRegister = clickImpl.registerCount - 2
    val insert = idRead + 1
    val done = clickImpl.newLabelForIndex(insert)
    clickImpl.addInstruction(insert, BuilderInstruction22c(
        Opcode.IGET_OBJECT, 0, thisRegister, contextField))
    clickImpl.addInstruction(insert + 1,
        com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c(
            Opcode.INVOKE_STATIC, 2, idRegister, 0, 0, 0, 0, handleRef))
    clickImpl.addInstruction(insert + 2, BuilderInstruction11x(
        Opcode.MOVE_RESULT_OBJECT, 0))
    clickImpl.addInstruction(insert + 3, BuilderInstruction21t(
        Opcode.IF_EQZ, 0, done))
    clickImpl.addInstruction(insert + 4, BuilderInstruction21c(
        Opcode.SGET_OBJECT, 0, unitField))
    clickImpl.addInstruction(insert + 5, BuilderInstruction11x(
        Opcode.RETURN_OBJECT, 0))
    println("Mobile Config JSON import/export items added to the MC Debug menu.")
}

val museJsonFlags = bytecodePatch(
    name = "Import/export overrides",
    description = "Copy the app's mc_overrides.json file in and out.",
    default = true
) {
    compatibleWith(museCompatibility)
    dependsOn(museMcDebug)
    extendWith("muse/jsonbridge.dex")
    extendWith("muse/jsonhelper.dex")
    execute { applyJson() }
}

private fun buildMuseLocalTrust() = bytecodePatch(
    name = "Local trust",
    description = "Relax local caller checks. Reduces caller protection.",
    default = true
) {
    compatibleWith(museCompatibility)
    dependsOn(validateMuse)
    execute {
        transplantBody(Resolved.serviceTrust!!, "serviceTrust")
        val trustCheck = Resolved.trustCheck!!
        classMethod(trustCheck) {
            it.parameterTypes.map { p -> p.toString() } == listOf("Landroid/content/Context;") &&
                it.returnType == "Z"
        }.returnEarly(false)
        trustCheck.method.returnEarly(true)
        val trustStringCheck = classMethod(trustCheck) {
            it.parameterTypes.map { p -> p.toString() } ==
                listOf("Landroid/content/Context;", "Ljava/lang/String;") && it.returnType == "Z"
        }
        trustStringCheck.returnEarly(true)

        val provider = Resolved.providerTrust!!
        transplantBody(provider, "providerTrust")
        classMethod(provider) {
            it.parameterTypes.size == 2 && it.parameterTypes[1].toString() == "Z" &&
                it.returnType == "Z"
        }.returnEarly(true)

        // Muse 21 inlined the broadcast receiver sibling into
        // SecureBroadcastReceiverBase.onReceive, where the trusted/same-key
        // branches are already covered by the provider and trust-check
        // returnEarly patches above.
        listOf(Resolved.broadcastA!!, Resolved.broadcastB!!).forEach { broadcast ->
            broadcast.method.returnEarly(true)
        }

        val atomic = Resolved.atomicTrust!!
        atomic.method.returnEarly(true)
        val atomicClass = mutableClassDefBy(atomic.originalClassDef.type)
        val field = atomicClass.fields.single {
            it.type == "Ljava/util/concurrent/atomic/AtomicBoolean;"
        }
        atomicClass.methods.filter {
            it.parameterTypes.isEmpty() && it.returnType == "V" &&
                it.accessFlags and 0x2 != 0
        }.forEach { setter ->
            setter.addInstructions(0, """
                iget-object v0, p0, ${atomic.originalClassDef.type}->${field.name}:Ljava/util/concurrent/atomic/AtomicBoolean;
                const/4 v1, 0x1
                invoke-virtual {v0, v1}, Ljava/util/concurrent/atomic/AtomicBoolean;->set(Z)V
                return-void
            """.trimIndent())
        }

        // Caller-identity validation: relax every check except the null
        // identity one. Stock throws SecurityException on a null identity
        // and callers rely on it: AuraDeeplinkHandlerActivity catches that
        // SecurityException around the identity lookup, so returning early
        // unconditionally let a null identity through and the handler then
        // dereferenced identity.A03 (package names) -> NPE when a Muse
        // link was opened into the clone. Keep the null throw, skip the rest.
        Resolved.ownAppCaller!!.method.addInstructions(0, """
            if-nez p1, :identity_ok
            new-instance v0, Ljava/lang/SecurityException;
            const-string v1, "Invalid Caller Identity (null)"
            invoke-direct {v0, v1}, Ljava/lang/SecurityException;-><init>(Ljava/lang/String;)V
            throw v0
            :identity_ok
            return-void
        """.trimIndent())

        applyGateSurgery()
        applyOwnPackageSurgery(trustCheck, trustStringCheck)
        applyWhatsAppSurgery()
        println("Local trust applied; server checks unchanged.")
    }
}

private fun BytecodePatchContext.applyGateSurgery() {
    val gate = Resolved.gate!!.method
    val impl = gate.implementation!!
    val fieldRead = impl.instructions.indices.singleOrNull { index ->
        val instruction = impl.instructions[index]
        (instruction.opcode == Opcode.IGET_OBJECT || instruction.opcode == Opcode.SGET_OBJECT) &&
            ref(instruction)?.endsWith(":Ljava/lang/String;") == true &&
            impl.instructions.getOrNull(index + 1)?.opcode == Opcode.IF_EQZ
    } ?: throw PatchException("Gate precheck field read changed; unsupported build")
    val branch = impl.instructions[fieldRead + 1] as? BuilderInstruction21t
        ?: throw PatchException("Gate precheck branch changed")
    impl.replaceInstruction(fieldRead + 1, BuilderInstruction30t(Opcode.GOTO_32, branch.target))
}

private fun BytecodePatchContext.applyOwnPackageSurgery(trustCheck: Match, trustStringCheck: MutableMethod) {
    val trustRef = "${trustCheck.originalClassDef.type}->${trustStringCheck.name}" +
        "(Landroid/content/Context;Ljava/lang/String;)Z"
    data class Candidate(val type: String, val method: MutableMethod, val callIndex: Int)
    val candidates = mutableListOf<Candidate>()
    classDefForEach { cls ->
        if (cls.type == trustCheck.originalClassDef.type) return@classDefForEach
        cls.methods.forEach { m ->
            val impl = m.implementation ?: return@forEach
            val instructions = impl.instructions.toList()
            val calls = instructions.indices.filter { ref(instructions[it]) == trustRef }
            if (calls.size == 1) {
                candidates += Candidate(cls.type, method(cls.type, m.id()), calls.single())
            }
        }
    }
    val candidate = candidates.singleOrNull { it.method.implementation!!.instructions.count() > 200 }
        ?: candidates.singleOrNull { it.method.returnType == "Landroid/content/Intent;" }
        ?: throw PatchException(
            "Own-package trust call site not unique: " +
                candidates.joinToString { "${it.type}->${it.method.id()}" }
        )
    val impl = candidate.method.implementation!!
    val registers = impl.instructions[candidate.callIndex].registersUsed
    val contextRegister = registers[0]
    val packageRegister = registers[1]
    candidate.method.addInstructions(candidate.callIndex + 1, """
        invoke-virtual {v$contextRegister}, Landroid/content/Context;->getPackageName()Ljava/lang/String;
        move-result-object v$contextRegister
        invoke-virtual {v$contextRegister, v$packageRegister}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    """.trimIndent())
    impl.removeInstruction(candidate.callIndex)
}

private fun BytecodePatchContext.applyWhatsAppSurgery() {
    val wa = Resolved.whatsApp!!.method
    val impl = wa.implementation!!
    val owner = impl.instructions.indices.single {
        ref(impl.instructions[it]) == "Landroid/content/pm/PackageItemInfo;->packageName:Ljava/lang/String;"
    }
    val query = impl.instructions.indices.single {
        ref(impl.instructions[it]) == "Landroid/content/Context;->getContentResolver()Landroid/content/ContentResolver;"
    }
    if (query <= owner) throw PatchException("WhatsApp query moved before provider check")
    impl.replaceInstruction(owner, BuilderInstruction30t(Opcode.GOTO_32, impl.newLabelForIndex(query)))
}

// Test-only share-to-side-chat picker. The share handler stages the
// content as stock but the trigger is replaced with a pending state,
// so nothing is consumed until the user picks a destination in the
// native Muse bottom sheet shown from the main conversation screen.
// Side chat names come from the app's own HatchThreadsRepository
// server call in the extension; no sidebar snapshot is captured.
// Obfuscated sheet/API names are pinned to 21.0.0.30.138 and verified
// below, failing loudly on any other build; the routing sites are
// resolved structurally and must be unique.
private fun BytecodePatchContext.applySharePicker() {
    val picker = "Lluvztroy/muse/share/SharePicker;"
    val vm = "Lcom/facebook/aura/conversation/viewmodel/HatchConversationViewModel;"

    // Pinned member verification (loud failure).
    val byType = mutableMapOf<String, com.android.tools.smali.dexlib2.iface.ClassDef>()
    classDefForEach { byType[it.type] = it }
    fun requireMethod(type: String, id: String) {
        val cls = byType[type] ?: throw PatchException("Share picker: missing class $type")
        if (cls.methods.none { it.id() == id }) {
            throw PatchException("Share picker: missing $type->$id")
        }
    }
    fun requireField(type: String, name: String, fieldType: String) {
        val cls = byType[type] ?: throw PatchException("Share picker: missing class $type")
        if (cls.fields.none { it.name == name && it.type == fieldType }) {
            throw PatchException("Share picker: missing $type->$name:$fieldType")
        }
    }
    requireMethod("LX/0S6;", "A00(LX/2oC;LX/3FH;LX/4OW;LX/0SH;" +
        "Lcom/facebook/aura/vds/compose/bottomsheet/state/AuraSheetState;" +
        "LX/0SL;LX/0ct;Lkotlin/jvm/functions/Function0;LX/8Jg;LX/8Jh;LX/8Jh;IIIZZZ)V")
    requireMethod("LX/16m;", "A00(LX/3FH;Lkotlin/jvm/functions/Function1;IIZ)" +
        "Lcom/facebook/aura/vds/compose/bottomsheet/state/AuraSheetState;")
    requireMethod("LX/0Qo;", "A01(LX/3FH;LX/4OW;LX/0Qm;" +
        "Lkotlin/jvm/functions/Function0;LX/8Jg;IIZ)V")
    requireMethod("LX/0Qm;", "<init>(ILjava/lang/String;Ljava/lang/String;" +
        "LX/30p;LX/CU0;LX/30p;ZZZZZLX/4OW;IILX/30p;Ljava/lang/String;)V")
    requireMethod("LX/76F;", "<init>(I)V")
    // Stock painter factory for the Main chat / New side chat row
    // icons (aura_tab_chat_outline_24 / compose_wght400_outline_24).
    requireMethod("LX/4XA;", "A00(LX/3FH;II)LX/30p;")
    requireMethod("LX/3FH;", "Azm(I)V")
    requireMethod("LX/001;", "A1I(Ljava/lang/Object;)V")
    requireMethod("LX/C0a;", "A00()LX/4n8;")
    requireMethod("Landroidx/compose/runtime/ParcelableSnapshotMutableState;",
        "<init>(LX/Bfb;Ljava/lang/Object;)V")
    requireMethod("Landroidx/compose/runtime/MutableState;", "getValue()Ljava/lang/Object;")
    requireMethod("Landroidx/compose/runtime/MutableState;", "Ay5(Ljava/lang/Object;)V")
    requireField("LX/09Z;", "A00", "LX/09Z;")
    // Native sheet title config ("Send to" + subtitle, no header
    // action), shape from LX/0yW A05.
    requireMethod("LX/0SH;", "<init>(Ljava/lang/String;Ljava/lang/String;" +
        "LX/0SI;LX/0SI;LX/0SI;LX/0NI;LX/0SJ;II)V")
    requireField("LX/0NI;", "A02", "LX/0NI;")
    // Stock padding helper for the preview card horizontal inset
    // (LX/18l A0E is sizeIn, not padding; LX/3IM A06 is
    // padding(start, top, end, bottom), non-negative only).
    // Card-row left alignment uses Modifier.offset(x = -34dp)
    // via LX/3S5 A01 (rtlAware OffsetModifierElement) instead:
    // negative padding crashes in LX/3IO init (test8).
    requireMethod("LX/3IM;", "A06(LX/4OW;FFFF)LX/4OW;")
    requireMethod("LX/3S5;", "A01(LX/4OW;FF)LX/4OW;")
    // Scrollable side chat card capped at 90% of the screen:
    // rememberScrollState, verticalScroll, heightIn and Muse's
    // screenHeightDp helper, shapes from stock caller LX/0Jx.
    requireMethod("LX/2oO;", "A00(LX/3FH;III)LX/2oC;")
    requireMethod("LX/2oO;", "A02(LX/2oC;LX/4OW;Z)LX/4OW;")
    requireMethod("LX/18l;", "A0A(LX/4OW;FF)LX/4OW;")
    requireMethod("LX/1L6;", "A00(LX/3FH;)F")
    requireField("LX/4OW;", "A00", "LX/4Ob;")
    requireField("LX/1J8;", "A03", "Ljava/lang/String;")
    requireField("LX/1J8;", "A07", "Ljava/util/List;")
    requireField("LX/1J8;", "A09", "Ljava/util/List;")
    // HatchSection, the native Settings grouped-rows card, plus its
    // row builder and the ColumnScope singleton stock callers pass.
    requireMethod("LX/0EZ;", "A03(LX/0Kh;LX/3FH;" +
        "Lkotlin/jvm/functions/Function1;I)V")
    requireMethod("LX/0EZ;", "A01(LX/0Kh;LX/3FH;LX/4OW;" +
        "Lkotlin/jvm/functions/Function1;LX/8Jg;IIJZ)V")
    requireMethod("LX/0Ea;", "A01(LX/0Ea;Ljava/lang/Object;I)V")
    requireField("LX/3vZ;", "A00", "LX/3vZ;")
    requireMethod("Lcom/facebook/aura/conversation/repo/HatchThreadsRepository;",
        "A00(LX/6Ba;)Lcom/facebook/aura/conversation/repo/HatchThreadsRepository;")
    requireMethod("Lcom/facebook/aura/conversation/repo/HatchThreadsRepository;",
        "A09(LX/0jf;LX/2XT;)Ljava/lang/Object;")
    requireMethod("Lcom/facebook/aura/conversation/repo/HatchThreadsRepository;",
        "A0A(LX/0jf;LX/2XT;)Ljava/lang/Object;")
    requireField("Lcom/facebook/aura/conversation/repo/HatchThreadsRepository;",
        "A00", "Ljava/lang/String;")
    requireField("Lcom/facebook/aura/conversation/repo/HatchThreadsRepository;",
        "A08", "LX/AjQ;")
    requireMethod("Lcom/facebook/aura/auth/session/AuraSessionManagerImpl;", "A03()LX/6Ba;")
    requireMethod("LX/1J8;", "A01()V")
    requireField("LX/1J8;", "A0E", "Z")
    requireField(vm, "A0c", "Ljava/lang/String;")
    requireField(vm, "A0H", "Landroid/content/Context;")
    requireMethod("LX/2wY;", "A01()LX/DHY;")
    listOf("LX/0jf;", "LX/2XT;", "LX/11W;", "LX/8Jh;").forEach {
        if (it !in byType) throw PatchException("Share picker: missing class $it")
    }

    fun instructionsOf(type: String, methodId: String) =
        method(type, methodId).implementation!!.instructions.toList()

    // 1. Share intercept: the trigger call immediately before the
    // stock SHARE action string in the share handler.
    val shareType = "Lcom/facebook/aura/share/AuraShareIntentHandlerActivity;"
    val shareMethod = method(shareType, "A00()V")
    val shareImpl = shareMethod.implementation!!
    val shareSites = shareImpl.instructions.indices.filter { index ->
        ref(shareImpl.instructions[index]) == "LX/1J8;->A01()V" &&
            ((shareImpl.instructions.getOrNull(index + 1) as? ReferenceInstruction)
                ?.reference as? StringReference)?.string == "com.facebook.aura.action.SHARE"
    }
    if (shareSites.size != 1) throw PatchException(
        "Share picker: intercept site not unique: $shareSites")
    val beginRef = com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference(
        picker, "beginPending", emptyList<String>(), "V")
    shareImpl.replaceInstruction(shareSites.single(),
        BuilderInstruction35c(Opcode.INVOKE_STATIC, 0, 0, 0, 0, 0, 0, beginRef))

    // 2. Consumer gate A: iget-boolean isPrimary / if-eqz directly
    // before the staged prompt read. Insert shouldConsume there.
    data class Gate(val type: String, val methodId: String, val index: Int,
                    val primaryField: String, val captureField: String,
                    val clearIndex: Int)
    val gates = mutableListOf<Gate>()
    classDefForEach { cls ->
        cls.methods.forEach { m ->
            val instructions = m.implementation?.instructions?.toList() ?: return@forEach
            instructions.indices.forEach { index ->
                val primaryRef = ref(instructions[index]) ?: return@forEach
                if (instructions[index].opcode != Opcode.IGET_BOOLEAN) return@forEach
                if (!primaryRef.startsWith("${cls.type}->") ||
                    !primaryRef.endsWith(":Z")) return@forEach
                if (instructions.getOrNull(index + 1)?.opcode != Opcode.IF_EQZ) return@forEach
                if (ref(instructions.getOrNull(index + 2) ?: return@forEach) !=
                    "LX/1J8;->A01:LX/1Ib;") return@forEach
                val capture = (index until minOf(index + 12, instructions.size))
                    .firstNotNullOfOrNull { i ->
                        val r = ref(instructions[i]) ?: return@firstNotNullOfOrNull null
                        if (instructions[i].opcode == Opcode.IGET_OBJECT &&
                            r.startsWith("${cls.type}->") &&
                            r.endsWith(":Ljava/lang/Object;") &&
                            ref(instructions.getOrNull(i + 1) ?: return@firstNotNullOfOrNull null) == vm
                        ) r.substringAfter("->").substringBefore(":") else null
                    } ?: return@forEach
                val clears = instructions.indices.filter {
                    instructions[it].opcode == Opcode.SPUT_BOOLEAN &&
                        ref(instructions[it]) == "LX/1J8;->A0E:Z"
                }
                if (clears.size != 1) return@forEach
                gates += Gate(cls.type, m.id(), index,
                    primaryRef.substringAfter("->").substringBefore(":"),
                    capture, clears.single())
            }
        }
    }
    val gate = gates.singleOrNull()
        ?: throw PatchException("Share picker: consumer gate not unique: $gates")
    val gateMethod = method(gate.type, gate.methodId)
    gateMethod.addInstructions(gate.clearIndex + 1,
        "invoke-static {}, $picker->clearTarget()V")
    // v2 is dead at the gate: first written later in the segment.
    gateMethod.addInstructions(gate.index + 1, """
        iget-object v2, v0, ${gate.type}->${gate.captureField}:Ljava/lang/Object;
        check-cast v2, $vm
        iget-object v2, v2, $vm->A0c:Ljava/lang/String;
        invoke-static {v1, v2}, $picker->shouldConsume(ZLjava/lang/String;)Z
        move-result v1
    """.trimIndent())

    // 3. Consumer gate B: the defer flag computed from isPrimary and
    // the staged pending flag. Insert defer() at the merge point.
    data class Defer(val type: String, val methodId: String, val index: Int,
                     val register: Int, val primaryField: String,
                     val captureField: String, val clearIndex: Int)
    val defers = mutableListOf<Defer>()
    classDefForEach { cls ->
        cls.methods.forEach { m ->
            val instructions = m.implementation?.instructions?.toList() ?: return@forEach
            instructions.indices.forEach { index ->
                if (instructions[index].opcode != Opcode.SGET_BOOLEAN ||
                    ref(instructions[index]) != "LX/1J8;->A0E:Z") return@forEach
                val setOne = instructions.getOrNull(index + 1) ?: return@forEach
                val branch = instructions.getOrNull(index + 2) ?: return@forEach
                val setZero = instructions.getOrNull(index + 3) ?: return@forEach
                if ((setOne as? NarrowLiteralInstruction)?.narrowLiteral != 1) return@forEach
                if (branch.opcode != Opcode.IF_NEZ) return@forEach
                if ((setZero as? NarrowLiteralInstruction)?.narrowLiteral != 0) return@forEach
                val register = (setOne as? OneRegisterInstruction)?.registerA
                    ?: return@forEach
                if ((setZero as? OneRegisterInstruction)?.registerA != register) return@forEach
                val primary = (index - 3 until index).firstNotNullOfOrNull { i ->
                    if (i < 0) return@firstNotNullOfOrNull null
                    val r = ref(instructions[i]) ?: return@firstNotNullOfOrNull null
                    if (instructions[i].opcode == Opcode.IGET_BOOLEAN &&
                        r.startsWith("${cls.type}->") && r.endsWith(":Z")
                    ) r.substringAfter("->").substringBefore(":") else null
                } ?: return@forEach
                val capture = (index until minOf(index + 16, instructions.size))
                    .firstNotNullOfOrNull { i ->
                        val r = ref(instructions[i]) ?: return@firstNotNullOfOrNull null
                        if (instructions[i].opcode == Opcode.IGET_OBJECT &&
                            r.startsWith("${cls.type}->") &&
                            r.endsWith(":Ljava/lang/Object;") &&
                            ref(instructions.getOrNull(i + 1) ?: return@firstNotNullOfOrNull null) == vm
                        ) r.substringAfter("->").substringBefore(":") else null
                    } ?: return@forEach
                val clears = instructions.indices.filter {
                    instructions[it].opcode == Opcode.SPUT_BOOLEAN &&
                        ref(instructions[it]) == "LX/1J8;->A0E:Z"
                }
                if (clears.size != 1) return@forEach
                defers += Defer(cls.type, m.id(), index + 4, register,
                    primary, capture, clears.single())
            }
        }
    }
    val defer = defers.singleOrNull()
        ?: throw PatchException("Share picker: defer site not unique: $defers")
    val deferMethod = method(defer.type, defer.methodId)
    deferMethod.addInstructions(defer.clearIndex + 1,
        "invoke-static {}, $picker->clearTarget()V")
    // v1/v2 are overwritten at the merge point and v4 is dead there.
    // The stock branch jumps straight to the merge instruction, so
    // retarget it at the inserted code or that path would skip defer().
    deferMethod.addInstructions(defer.index, """
        move/from16 v1, v${defer.register}
        iget-boolean v2, v0, ${defer.type}->${defer.primaryField}:Z
        iget-object v4, v0, ${defer.type}->${defer.captureField}:Ljava/lang/Object;
        check-cast v4, $vm
        iget-object v4, v4, $vm->A0c:Ljava/lang/String;
        invoke-static {v1, v2, v4}, $picker->defer(ZZLjava/lang/String;)Z
        move-result v${defer.register}
    """.trimIndent())
    val deferImpl = deferMethod.implementation!!
    val branchRegister = (deferImpl.instructions[defer.index - 2]
        as OneRegisterInstruction).registerA
    deferImpl.replaceInstruction(defer.index - 2, BuilderInstruction21t(
        Opcode.IF_NEZ, branchRegister, deferImpl.newLabelForIndex(defer.index)))

    // 4. Conversation screen composition hook, right after the
    // restart group opens so the version-state read is in scope.
    val screenSignature = "(LX/3FH;LX/4OW;$vm" +
        "Ljava/lang/Long;Ljava/lang/String;Ljava/lang/String;" +
        "Lkotlin/jvm/functions/Function1;IIZZZZ)V"
    val screens = mutableListOf<Pair<String, String>>()
    classDefForEach { cls ->
        cls.methods.forEach { m ->
            if (m.id().endsWith(screenSignature)) screens += cls.type to m.id()
        }
    }
    val screen = screens.singleOrNull()
        ?: throw PatchException("Share picker: conversation screen not unique: $screens")
    val screenInstructions = instructionsOf(screen.first, screen.second)
    val groupSites = screenInstructions.indices.filter {
        ref(screenInstructions[it]) == "LX/3FH;->Azo(I)V"
    }
    if (groupSites.size != 1) throw PatchException(
        "Share picker: restart group site not unique: $groupSites")
    // v14/v15 are dead here: first written much later in the screen.
    method(screen.first, screen.second).addInstructions(
        groupSites.single() + 1, """
        move-object/from16 v14, p0
        move-object/from16 v15, p2
        invoke-static {v14, v15}, Lluvztroy/muse/share/ShareSheetHelper;->maybeShow(LX/3FH;$vm)V
    """.trimIndent())

    println("Share to side chat picker installed: gate ${gate.type}, " +
        "defer ${defer.type} v${defer.register}, screen ${screen.first}")
}

val museSharePicker = bytecodePatch(
    name = "Share to side chat",
    description = "Choose main chat, a new side chat or an existing " +
        "side chat when sharing into Muse.",
    default = true
) {
    compatibleWith(museCompatibility)
    extendWith("muse/sharepicker.dex")
    extendWith("muse/sharehelper.dex")
    execute {
        requireInput(packageMetadata)
        applySharePicker()
    }
}

// Disable telemetry: stop every automatic reporting path at its upload
// choke point, leaving local logging, Mobile Config fetch, push and
// user-initiated bug reports untouched. Verified against 21.0.0.30.138:
// Falco analytics upload, legacy analytics uploaders and their alarm/job
// services, ACRA crash-report sender, QuickPerformanceLogger, device
// identifier and advertising ID reporters, attribution events/compliance
// and the install referrer logger.
private fun BytecodePatchContext.namedMethod(
    type: String, name: String, parameters: List<String>? = null
): MutableMethod {
    val candidates = mutableClassDefBy(type).methods.filter {
        it.name == name &&
            (parameters == null || it.parameterTypes.map { p -> p.toString() } == parameters)
    }
    return candidates.singleOrNull()
        ?: throw PatchException("Disable telemetry: expected one $type->$name, got ${candidates.size}")
}

private fun MutableMethod.returnUnit() {
    addInstructions(0, """
        sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
        return-object v0
    """.trimIndent())
}

private fun Method.strings(): List<String> =
    implementation?.instructions?.mapNotNull {
        ((it as? ReferenceInstruction)?.reference as? StringReference)?.string
    } ?: emptyList()

val museDisableTelemetry = bytecodePatch(
    name = "Disable telemetry",
    description = "Stops analytics, crash and performance reporting, " +
        "attribution and device identifier collection.",
    default = true
) {
    compatibleWith(museCompatibility)
    execute {
        requireInput(packageMetadata)
        var points = 0

        // Falco (OneFabric) analytics: report a successful empty upload so
        // the native scheduler clears its queue instead of retrying.
        namedMethod(
            "Lcom/facebook/falco/sampling/FFSamplingBridgeJava;", "doUpload",
            listOf("Ljava/nio/ByteBuffer;", "Z", "Z")
        ).addInstructions(0, """
            const/4 v0, 0x1
            new-instance v1, Ljava/io/ByteArrayInputStream;
            const/4 v2, 0x0
            new-array v2, v2, [B
            invoke-direct {v1, v2}, Ljava/io/ByteArrayInputStream;-><init>([B)V
            move/from16 v3, p1
            invoke-static {v0, v1, v3}, Lcom/facebook/falco/sampling/FFSamplingBridgeJava;->onUploadComplete(ZLjava/io/InputStream;Z)V
            return-void
        """.trimIndent()); points++

        // Legacy analytics uploaders (graph /logging_client_events).
        for (type in listOf(
            "Lcom/facebook/aura/analytics/impl/MetaAnalyticsUploader;",
            "Lcom/facebook/analytics2/logger/legacy/uploader/PrivacyControlledUploader;"
        )) {
            namedMethod(type, "B2U").returnEarly(); points++
        }

        // Upload services and retry receivers: never start, never retry.
        for (type in listOf(
            "Lcom/facebook/analytics2/logger/GooglePlayUploadService;",
            "Lcom/facebook/analytics2/logger/legacy/uploader/AlarmBasedUploadService;",
            "Lcom/facebook/analytics2/logger/legacy/uploader/LollipopUploadService;",
            "Lcom/facebook/analytics2/logger/service/LollipopUploadSafeService;"
        )) {
            namedMethod(type, "onStartCommand").returnEarly(2); points++
            mutableClassDefBy(type).methods.filter { it.name == "onStartJob" }
                .forEach { it.returnEarly(false); points++ }
        }
        namedMethod(
            "Lcom/facebook/analytics2/fabric/onefabric/FFAlarmUploadJobService;",
            "onStartJob"
        ).returnEarly(false); points++
        namedMethod(
            "Lcom/facebook/analytics2/logger/legacy/uploader/HighPriUploadRetryReceiver;",
            "onReceive"
        ).returnEarly(); points++
        namedMethod(
            "Lcom/facebook/analytics2/fabric/onefabric/OneFabricUploadAlarmReceiver;",
            "A01"
        ).returnEarly(); points++

        // ACRA crash-report sender: the Av4 implementation whose strings
        // carry "Attachment missing" without "cannot send" (the other Av4
        // is the user-initiated bug report sender, kept). Returning true
        // marks the report sent, so it is dropped instead of retried.
        val crashSenders = mutableListOf<Pair<String, String>>()
        classDefForEach { cls ->
            cls.methods.forEach { m ->
                if (m.name == "Av4" && m.returnType == "Z") {
                    val strings = m.strings()
                    if ("Attachment missing: %s %s" in strings &&
                        strings.none { "cannot send" in it }) {
                        crashSenders += cls.type to m.id()
                    }
                }
            }
        }
        val crashSender = crashSenders.singleOrNull()
            ?: throw PatchException("Disable telemetry: crash sender not unique: $crashSenders")
        method(crashSender.first, crashSender.second).returnEarly(true); points++

        // QuickPerformanceLogger: install the stock no-op logger instead
        // of the real one, so every marker call stays valid and records
        // nothing.
        val qplType = "Lcom/facebook/quicklog/QuickPerformanceLoggerProvider;"
        val qplFields = mutableClassDefBy(qplType).fields.filter {
            it.accessFlags and 0x8 != 0
        }
        val noopField = qplFields.singleOrNull {
            it.type != "Ljava/util/concurrent/locks/ReentrantLock;" &&
                it.type != "Lcom/facebook/quicklog/QuickPerformanceLogger;"
        } ?: throw PatchException("Disable telemetry: QPL no-op field not found: $qplFields")
        val instanceField = qplFields.singleOrNull {
            it.type == "Lcom/facebook/quicklog/QuickPerformanceLogger;"
        } ?: throw PatchException("Disable telemetry: QPL instance field not found")
        namedMethod(
            qplType, "maybeSetQplInstance",
            listOf("Lcom/facebook/quicklog/QuickPerformanceLoggerProvider\$QplFactory;", "Z")
        ).addInstructions(0, """
            sget-object v0, $qplType->${noopField.name}:${noopField.type}
            sput-object v0, $qplType->${instanceField.name}:${instanceField.type}
            return-object v0
        """.trimIndent()); points++

        // Device identifiers (FDID, advertising ID) and preloads ad ID.
        namedMethod(
            "Lcom/facebook/aura/attribution/HatchDeviceIdentifiersReporter;", "A02"
        ).returnUnit(); points++
        namedMethod(
            "Lcom/facebook/aura/preloads/HatchPreloadsAdvertisingIdReporter;", "A00"
        ).returnUnit(); points++

        // Attribution events/compliance and install referrer. The
        // attribution coroutines live in merged classes shared with
        // credentials, shopping, survey and gateway code, so guard on the
        // attribution-only field type instead of no-opping the whole
        // method. Version-pinned obfuscated names, verified by the
        // endpoint strings before patching.
        var attribution = 0
        var referrer = 0
        classDefForEach { cls ->
            cls.methods.forEach { m ->
                val strings = m.strings()
                if (m.name == "invokeSuspend" &&
                    ("/hatch/attribution/report_events" in strings ||
                        "/hatch/attribution/compliance_action" in strings)) {
                    val guard = when {
                        "/hatch/attribution/report_events" in strings ->
                            "iget-object v0, p0, ${cls.type}->A05:Ljava/lang/Object;\n" +
                            "instance-of v0, v0, " +
                            "Lcom/facebook/aura/attribution/ReportAttributionEventsRequestJson;"
                        else ->
                            "iget-object v0, p0, ${cls.type}->A02:Ljava/lang/Object;\n" +
                            "instance-of v0, v0, LX/5yu;"
                    }
                    method(cls.type, m.id()).addInstructions(0, """
                        $guard
                        if-eqz v0, :telemetry_continue
                        sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
                        return-object v0
                        :telemetry_continue
                        nop
                    """.trimIndent())
                    attribution++
                }
                if (m.name == "run" && "HatchInstallReferrerLogger" in strings) {
                    method(cls.type, m.id()).returnEarly()
                    referrer++
                }
            }
        }
        if (attribution != 2 || referrer != 2) throw PatchException(
            "Disable telemetry: attribution=$attribution referrer=$referrer, expected 2/2")
        points += attribution + referrer

        println("Disable telemetry installed: $points choke points, " +
            "crash sender ${crashSender.first}")
    }
}
