# Test-only share picker sheet. Native Muse inline bottom sheet
# (LX/0S6) and native menu rows (LX/0Qo A01 with LX/0Qm items),
# call shapes and default masks copied from the stock inline sheet
# caller LX/0Kw A0A and row caller LX/0Qp invoke on 21.0.0.30.138.
# The sheet is emitted inside an always-present replaceable group
# (LX/3FH Azm / LX/001 A1I, the stock conditional-composable shape):
# emitting rememberSaveable-backed sheet state conditionally with no
# group consumed slots belonging to following stock code and crashed
# with String cannot be cast to LX/4Gs in LX/4Gp A02. Sheet state
# mask is 7 (all defaults, null confirm lambda) like stock callers
# LX/0Ip/LX/0KU/LX/0S6 itself; mask 5 in LX/0Kw pairs with an
# explicit confirm lambda, which we do not pass.
.class public final Lluvztroy/muse/share/ShareSheetHelper;
.super Ljava/lang/Object;
.source ""

.method private constructor <init>()V
    .locals 0
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V
    return-void
.end method

.method public static maybeShow(LX/3FH;Lcom/facebook/aura/conversation/viewmodel/HatchConversationViewModel;)V
    .locals 18
    move-object/from16 v13, p0
    move-object/from16 v15, p1
    move-object/from16 v17, p0
    invoke-static {}, Lluvztroy/muse/share/SharePicker;->versionState()Ljava/lang/Object;
    move-result-object v0
    if-nez v0, :have_state
    invoke-static {}, LX/C0a;->A00()LX/4n8;
    move-result-object v0
    check-cast v0, LX/Bfb;
    const/4 v1, 0x0
    invoke-static {v1}, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;
    move-result-object v1
    new-instance v2, Landroidx/compose/runtime/ParcelableSnapshotMutableState;
    invoke-direct {v2, v0, v1}, Landroidx/compose/runtime/ParcelableSnapshotMutableState;-><init>(LX/Bfb;Ljava/lang/Object;)V
    invoke-static {v2}, Lluvztroy/muse/share/SharePicker;->setVersionState(Ljava/lang/Object;)V
    move-object v0, v2
    :have_state
    check-cast v0, Landroidx/compose/runtime/MutableState;
    invoke-interface {v0}, Landroidx/compose/runtime/MutableState;->getValue()Ljava/lang/Object;
    const v0, 0x1a2b3c4d
    invoke-interface {v13, v0}, LX/3FH;->Azm(I)V
    iget-object v0, v15, Lcom/facebook/aura/conversation/viewmodel/HatchConversationViewModel;->A0H:Landroid/content/Context;
    iget-object v1, v15, Lcom/facebook/aura/conversation/viewmodel/HatchConversationViewModel;->A0c:Ljava/lang/String;
    invoke-static {v0, v1}, Lluvztroy/muse/share/SharePicker;->onCompose(Landroid/content/Context;Ljava/lang/String;)Z
    move-result v0
    if-eqz v0, :done
    # Build the LX/0SH title config FIRST: its ctor range v3..v12
    # puts the title String in v4, which is also the sheet call's
    # AuraSheetState slot. Building it after the state call
    # overwrote v4 with the String and ART rejected the class
    # (VerifyError, test4). State result lands in v4 last.
    # Native sheet title config LX/0SH, exact shape from stock
    # titled-sheet caller LX/0yW A05: title, subtitle, close
    # action slot, null action slots, LX/0NI A02, null, MAX_VALUE, MAX_VALUE. The
    # sheet renders the title with its own header component and
    # typography. Default mask drops bit 5 (0SH provided): 4082 ->
    # 4050, proven from LX/0S6 A00 body (bit 5 gates the 0SH
    # changed-check) and caller mask diff LX/0Kw 4082 vs LX/0yW
    # 4051 (bit 0 = 0SL default there; we still provide 0SL).
    # Bit 11 (fillHeight) and bit 1 (modifier) dropped below: 2000.
    new-instance v3, LX/0SH;
    const-string v4, "Send to"
    const-string v5, "Choose where to send the shared content"
    # No header action: the stock close action rendered as a back
    # chevron and he asked for it removed. Dismiss is swipe/scrim.
    const/4 v6, 0x0
    const/4 v7, 0x0
    const/4 v8, 0x0
    sget-object v9, LX/0NI;->A02:LX/0NI;
    const/4 v10, 0x0
    const v11, 0x7fffffff
    const v12, 0x7fffffff
    invoke-direct/range {v3 .. v12}, LX/0SH;-><init>(Ljava/lang/String;Ljava/lang/String;LX/0SI;LX/0SI;LX/0SI;LX/0NI;LX/0SJ;II)V
    const/4 v0, 0x0
    const/4 v1, 0x0
    const/4 v2, 0x7
    invoke-static {v13, v0, v1, v2, v1}, LX/16m;->A00(LX/3FH;Lkotlin/jvm/functions/Function1;IIZ)Lcom/facebook/aura/vds/compose/bottomsheet/state/AuraSheetState;
    move-result-object v4
    const/4 v0, 0x0
    move-object v1, v13
    # Sheet modifier heightIn(0, 90% of screen height): the sheet
    # wraps its content and stops where the side chat list ends,
    # capped at 90% of the screen; past that the side chat card
    # scrolls (its own cap is 90% minus the fixed reserve).
    # LX/1L6 A00 is Muse's screenHeightDp helper, LX/18l A0A is
    # the stock heightIn shape from LX/0Jx. Providing the
    # modifier clears $default bit 1 below: 2002 -> 2000.
    invoke-static {v13}, LX/1L6;->A00(LX/3FH;)F
    move-result v5
    const v6, 0x3f666666    # 0.90f
    mul-float/2addr v5, v6
    sget-object v2, LX/4OW;->A00:LX/4Ob;
    const/4 v6, 0x0
    invoke-static {v2, v6, v5}, LX/18l;->A0A(LX/4OW;FF)LX/4OW;
    move-result-object v2
    sget-object v5, LX/09Z;->A00:LX/09Z;
    const/4 v6, 0x0
    const/4 v7, 0x5
    const/4 v8, 0x0
    new-instance v9, Lluvztroy/muse/share/ShareClick;
    invoke-direct {v9, v7, v8}, Lluvztroy/muse/share/ShareClick;-><init>(ILjava/lang/String;)V
    move-object v7, v9
    const/4 v8, 0x0
    const/4 v9, 0x0
    new-instance v10, Lluvztroy/muse/share/ShareContent;
    invoke-direct {v10}, Lluvztroy/muse/share/ShareContent;-><init>()V
    const/4 v11, 0x0
    const/16 v12, 0x180
    # $default 2000: bit 11 (fillHeight default) and bit 1
    # (modifier default) both cleared, so bool3 and the heightIn
    # modifier above are used as provided. Clearing bit 11 is
    # the stock explicit-fillHeight shape (callers LX/0KU mask
    # 1969 and LX/1Z6 mask 2018 both clear bit 11).
    const/16 v13, 0x7d0
    const/4 v14, 0x0
    const/4 v15, 0x0
    # fillHeight=false (bool3, $fillHeight in LX/0S7/LX/0S8):
    # true (test13) applied fillMaxHeight in LX/0SE and the sheet
    # ran full height with empty space below the card. False
    # wraps content; the heightIn modifier caps it at 90%.
    const/16 v16, 0x0
    invoke-static/range {v0 .. v16}, LX/0S6;->A00(LX/2oC;LX/3FH;LX/4OW;LX/0SH;Lcom/facebook/aura/vds/compose/bottomsheet/state/AuraSheetState;LX/0SL;LX/0ct;Lkotlin/jvm/functions/Function0;LX/8Jg;LX/8Jh;LX/8Jh;IIIZZZ)V
    :done
    move-object/from16 v0, v17
    invoke-static {v0}, LX/001;->A1I(Ljava/lang/Object;)V
    return-void
.end method

.method public static content(LX/3FH;)V
    .locals 12
    invoke-static {}, Lluvztroy/muse/share/SharePicker;->versionState()Ljava/lang/Object;
    move-result-object v0
    if-eqz v0, :rows
    check-cast v0, Landroidx/compose/runtime/MutableState;
    invoke-interface {v0}, Landroidx/compose/runtime/MutableState;->getValue()Ljava/lang/Object;
    :rows
    const v2, 0x1a2b3c4e
    invoke-interface {p0, v2}, LX/3FH;->Azm(I)V
    # Preview of the shared content in its own HatchSection card,
    # above Main/New. Always-present group so the card appearing
    # never shifts slots of following code.
    const v2, 0x1a2b3c50
    invoke-interface {p0, v2}, LX/3FH;->Azm(I)V
    invoke-static {}, Lluvztroy/muse/share/SharePicker;->previewTitle()Ljava/lang/String;
    move-result-object v0
    invoke-virtual {v0}, Ljava/lang/String;->length()I
    move-result v0
    if-eqz v0, :preview_done
    # Preview card inset 16dp each side like the reference sheet,
    # instead of edge-to-edge. Full HatchSection LX/0EZ A01 with a
    # stock padding modifier LX/3IM A06(start,top,end,bottom);
    # $default 14 = A03 wrapper's 15 with the modifier bit (bit0)
    # cleared, header/background/spacer stay default.
    sget-object v0, LX/3vZ;->A00:LX/3vZ;
    move-object v1, p0
    sget-object v2, LX/4OW;->A00:LX/4Ob;
    const v3, 0x41800000    # 16.0f
    const/4 v4, 0x0
    const v5, 0x41800000    # 16.0f
    const/4 v6, 0x0
    invoke-static {v2, v3, v4, v5, v6}, LX/3IM;->A06(LX/4OW;FFFF)LX/4OW;
    move-result-object v2
    new-instance v3, Lluvztroy/muse/share/SharePreviewBuilder;
    invoke-direct {v3}, Lluvztroy/muse/share/SharePreviewBuilder;-><init>()V
    const/4 v4, 0x0
    const/4 v5, 0x6
    const/16 v6, 0xe
    const-wide/16 v7, 0x0
    const/4 v9, 0x0
    invoke-static/range {v0 .. v9}, LX/0EZ;->A01(LX/0Kh;LX/3FH;LX/4OW;Lkotlin/jvm/functions/Function1;LX/8Jg;IIJZ)V
    :preview_done
    invoke-static {p0}, LX/001;->A1I(Ljava/lang/Object;)V
    # Main chat and New side chat always show, inside their own
    # separate HatchSection card with the same 16dp horizontal
    # inset as the preview and side chat cards, divider between
    # them, icons retained. Always-present group so slots never
    # shift. No side chats: this is the only options card.
    const v2, 0x1a2b3c51
    invoke-interface {p0, v2}, LX/3FH;->Azm(I)V
    sget-object v0, LX/3vZ;->A00:LX/3vZ;
    move-object v1, p0
    sget-object v2, LX/4OW;->A00:LX/4Ob;
    const v3, 0x41800000    # 16.0f
    const/4 v4, 0x0
    const v5, 0x41800000    # 16.0f
    const/4 v6, 0x0
    invoke-static {v2, v3, v4, v5, v6}, LX/3IM;->A06(LX/4OW;FFFF)LX/4OW;
    move-result-object v2
    new-instance v3, Lluvztroy/muse/share/ShareFixedBuilder;
    invoke-direct {v3}, Lluvztroy/muse/share/ShareFixedBuilder;-><init>()V
    const/4 v4, 0x0
    const/4 v5, 0x6
    const/16 v6, 0xe
    const-wide/16 v7, 0x0
    const/4 v9, 0x0
    invoke-static/range {v0 .. v9}, LX/0EZ;->A01(LX/0Kh;LX/3FH;LX/4OW;Lkotlin/jvm/functions/Function1;LX/8Jg;IIJZ)V
    invoke-static {p0}, LX/001;->A1I(Ljava/lang/Object;)V
    # Always-present group so the card appearing after the fetch
    # (or a status row) never shifts slots of following code.
    :card_group
    const v2, 0x1a2b3c4f
    invoke-interface {p0, v2}, LX/3FH;->Azm(I)V
    # Scroll state and screen height are read unconditionally in
    # this always-present group so slots never shift when the
    # fetch lands. LX/2oO A00(composer, 0, 6, 0) is the stock
    # rememberScrollState call shape from LX/0S6 itself;
    # LX/1L6 A00(composer) is Muse's screenHeightDp helper.
    const/4 v0, 0x0
    const/4 v1, 0x6
    invoke-static {p0, v0, v1, v0}, LX/2oO;->A00(LX/3FH;III)LX/2oC;
    move-result-object v10
    invoke-static {p0}, LX/1L6;->A00(LX/3FH;)F
    move-result v11
    invoke-static {}, Lluvztroy/muse/share/SharePicker;->hasSideChats()Z
    move-result v0
    if-eqz v0, :status_row
    # Side chats inside HatchSection (the native Settings
    # grouped-rows card: theme card color, 22dp rounded shape,
    # dividers between rows), capped and scrollable: the sheet
    # may grow to 90% of the screen, the fixed header, preview
    # and Main/New cards reserve about 320dp of that, and the
    # card scrolls past the rest. Modifier chain: the same 16dp
    # horizontal inset as the preview card (LX/3IM A06 padding,
    # outermost so the card surface itself is inset), then the
    # stock shape from LX/0Jx: heightIn then LX/2oO A02
    # verticalScroll (state, modifier, enabled). Few side chats:
    # the card wraps its content and the sheet stays short.
    const v3, 0x3f666666    # 0.90f
    mul-float/2addr v11, v3
    const v3, 0x43a00000    # 320.0f fixed reserve
    sub-float/2addr v11, v3
    const v3, 0x43200000    # 160.0f floor
    cmpg-float v0, v11, v3
    if-gez v0, :cap_ok
    move v11, v3
    :cap_ok
    sget-object v2, LX/4OW;->A00:LX/4Ob;
    const v3, 0x41800000    # 16.0f
    const/4 v4, 0x0
    const v5, 0x41800000    # 16.0f
    const/4 v6, 0x0
    invoke-static {v2, v3, v4, v5, v6}, LX/3IM;->A06(LX/4OW;FFFF)LX/4OW;
    move-result-object v2
    const/4 v3, 0x0
    invoke-static {v2, v3, v11}, LX/18l;->A0A(LX/4OW;FF)LX/4OW;
    move-result-object v2
    const/4 v3, 0x1
    invoke-static {v10, v2, v3}, LX/2oO;->A02(LX/2oC;LX/4OW;Z)LX/4OW;
    move-result-object v2
    sget-object v0, LX/3vZ;->A00:LX/3vZ;
    move-object v1, p0
    new-instance v3, Lluvztroy/muse/share/ShareCardBuilder;
    invoke-direct {v3}, Lluvztroy/muse/share/ShareCardBuilder;-><init>()V
    const/4 v4, 0x0
    const/4 v5, 0x6
    const/16 v6, 0xe
    const-wide/16 v7, 0x0
    const/4 v9, 0x0
    invoke-static/range {v0 .. v9}, LX/0EZ;->A01(LX/0Kh;LX/3FH;LX/4OW;Lkotlin/jvm/functions/Function1;LX/8Jg;IIJZ)V
    goto :done
    # No side chats: only the two fixed options. A loading, error
    # or signed-out status row shows outside any card.
    :status_row
    invoke-static {}, Lluvztroy/muse/share/SharePicker;->rowCount()I
    move-result v1
    const/4 v0, 0x2
    if-le v1, v0, :done
    const v2, 0x1a2b3d02
    invoke-interface {p0, v2}, LX/3FH;->Azm(I)V
    invoke-static {p0, v0}, Lluvztroy/muse/share/ShareSheetHelper;->row(LX/3FH;I)V
    invoke-static {p0}, LX/001;->A1I(Ljava/lang/Object;)V
    :done
    invoke-static {p0}, LX/001;->A1I(Ljava/lang/Object;)V
    invoke-static {p0}, LX/001;->A1I(Ljava/lang/Object;)V
    return-void
.end method

.method public static row(LX/3FH;I)V
    .locals 10
    add-int/lit8 v2, p1, 0x1
    invoke-static {p1}, Lluvztroy/muse/share/SharePicker;->rowTitle(I)Ljava/lang/String;
    move-result-object v3
    # Native leading icons for the two fixed rows, loaded with the
    # stock painter factory LX/4XA A00(composer, resId, 0) exactly as
    # sidebar code calls it. Main chat: 0x7f0800c1
    # aura_tab_chat_outline_24, the CHAT tab speech-bubble icon from
    # the LX/1DB tab enum used by the sidebar Main chat row. New side
    # chat: 0x7f080128 compose_wght400_outline_24, the icon in
    # LX/0jZ A0Q (testTag hatch-new-side-chat-button). Side chat rows
    # keep no icon. Row groups are keyed by index in content(), so
    # the conditional painter call is slot-stable per row.
    const/4 v8, 0x0
    if-eqz p1, :main_icon
    const/4 v9, 0x1
    if-eq p1, v9, :new_icon
    goto :have_icon
    :main_icon
    const v9, 0x7f0800c1
    goto :load_icon
    :new_icon
    const v9, 0x7f080128
    :load_icon
    invoke-static {p0, v9, v8}, LX/4XA;->A00(LX/3FH;II)LX/30p;
    move-result-object v8
    :have_icon
    invoke-static {v2, v3, v8}, Lluvztroy/muse/share/ShareSheetHelper;->makeItem(ILjava/lang/String;LX/30p;)LX/0Qm;
    move-result-object v2
    invoke-static {p1}, Lluvztroy/muse/share/SharePicker;->rowAction(I)I
    move-result v3
    invoke-static {p1}, Lluvztroy/muse/share/SharePicker;->rowSession(I)Ljava/lang/String;
    move-result-object v4
    new-instance v5, Lluvztroy/muse/share/ShareClick;
    invoke-direct {v5, v3, v4}, Lluvztroy/muse/share/ShareClick;-><init>(ILjava/lang/String;)V
    move-object v0, p0
    const/4 v1, 0x0
    move-object v3, v5
    const/4 v4, 0x0
    const/4 v5, 0x0
    const/4 v6, 0x4
    const/4 v7, 0x0
    invoke-static/range {v0 .. v7}, LX/0Qo;->A01(LX/3FH;LX/4OW;LX/0Qm;Lkotlin/jvm/functions/Function0;LX/8Jg;IIZ)V
    return-void
.end method

.method public static previewRow(LX/3FH;)V
    .locals 10
    invoke-static {}, Lluvztroy/muse/share/SharePicker;->previewTitle()Ljava/lang/String;
    move-result-object v3
    invoke-static {}, Lluvztroy/muse/share/SharePicker;->previewKind()I
    move-result v9
    # Native preview icons: paperclip for files, image for images,
    # chat bubble for text, loaded with the stock painter factory.
    const v8, 0x7f0800c1
    const/4 v2, 0x1
    if-ne v9, v2, :preview_not_file
    const v8, 0x7f0802c9
    goto :preview_icon
    :preview_not_file
    const/4 v2, 0x2
    if-ne v9, v2, :preview_icon
    const v8, 0x7f08024f
    :preview_icon
    const/4 v2, 0x0
    invoke-static {p0, v8, v2}, LX/4XA;->A00(LX/3FH;II)LX/30p;
    move-result-object v8
    const/4 v2, 0x0
    invoke-static {v2, v3, v8}, Lluvztroy/muse/share/ShareSheetHelper;->makeItem(ILjava/lang/String;LX/30p;)LX/0Qm;
    move-result-object v2
    new-instance v5, Lluvztroy/muse/share/ShareClick;
    const/4 v3, 0x0
    const/4 v4, 0x0
    invoke-direct {v5, v3, v4}, Lluvztroy/muse/share/ShareClick;-><init>(ILjava/lang/String;)V
    move-object v0, p0
    const/4 v1, 0x0
    move-object v3, v5
    const/4 v4, 0x0
    const/4 v5, 0x0
    const/4 v6, 0x4
    const/4 v7, 0x0
    invoke-static/range {v0 .. v7}, LX/0Qo;->A01(LX/3FH;LX/4OW;LX/0Qm;Lkotlin/jvm/functions/Function0;LX/8Jg;IIZ)V
    return-void
.end method

.method public static cardRow(LX/3FH;I)V
    .locals 10
    # Side chat row inside the card, text-only. The stock menu row
    # reserves leading icon space (24dp icon + 10dp arrangement
    # gap) even with no icon, indenting the name to the Main/New
    # text column. Modifier.offset(x = -34dp) via the stock offset
    # helper LX/3S5 A01 (rtlAware OffsetModifierElement LX/3S6,
    # the shape stock callers use) shifts the row back by exactly
    # that reserve, so the name left-aligns where the Main/New
    # icons sit. Negative padding is not an option: the real
    # padding helper LX/3IM A06 rejects it at runtime (test8
    # crash, "Padding must be non-negative").
    add-int/lit8 v2, p1, 0x1
    invoke-static {p1}, Lluvztroy/muse/share/SharePicker;->rowTitle(I)Ljava/lang/String;
    move-result-object v3
    const/4 v8, 0x0
    invoke-static {v2, v3, v8}, Lluvztroy/muse/share/ShareSheetHelper;->makeItem(ILjava/lang/String;LX/30p;)LX/0Qm;
    move-result-object v2
    invoke-static {p1}, Lluvztroy/muse/share/SharePicker;->rowAction(I)I
    move-result v3
    invoke-static {p1}, Lluvztroy/muse/share/SharePicker;->rowSession(I)Ljava/lang/String;
    move-result-object v4
    new-instance v5, Lluvztroy/muse/share/ShareClick;
    invoke-direct {v5, v3, v4}, Lluvztroy/muse/share/ShareClick;-><init>(ILjava/lang/String;)V
    sget-object v1, LX/4OW;->A00:LX/4Ob;
    const v8, -1039663104 # -34.0f
    const/4 v9, 0x0
    invoke-static {v1, v8, v9}, LX/3S5;->A01(LX/4OW;FF)LX/4OW;
    move-result-object v1
    move-object v0, p0
    move-object v3, v5
    const/4 v4, 0x0
    const/4 v5, 0x0
    const/4 v6, 0x0
    const/4 v7, 0x0
    invoke-static/range {v0 .. v7}, LX/0Qo;->A01(LX/3FH;LX/4OW;LX/0Qm;Lkotlin/jvm/functions/Function0;LX/8Jg;IIZ)V
    return-void
.end method

.method private static makeItem(ILjava/lang/String;LX/30p;)LX/0Qm;
    .locals 17
    new-instance v0, LX/0Qm;
    move/from16 v1, p0
    move-object/from16 v2, p1
    const/4 v3, 0x0
    # v4 is the LX/0Qm leading-icon painter slot (field A06, rendered
    # by LX/0Qo A01); null keeps the stock no-icon row.
    move-object/from16 v4, p2
    const/4 v5, 0x0
    const/4 v6, 0x0
    const/4 v7, 0x0
    const/4 v8, 0x0
    const/4 v9, 0x0
    const/4 v10, 0x1
    const/4 v11, 0x0
    sget-object v12, LX/4OW;->A00:LX/4Ob;
    const/4 v13, 0x1
    const/4 v14, 0x1
    const/4 v15, 0x0
    const/16 v16, 0x0
    invoke-direct/range {v0 .. v16}, LX/0Qm;-><init>(ILjava/lang/String;Ljava/lang/String;LX/30p;LX/CU0;LX/30p;ZZZZZLX/4OW;IILX/30p;Ljava/lang/String;)V
    return-object v0
.end method
