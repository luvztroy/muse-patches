# HatchSection (LX/0EZ, the native Settings grouped-rows card)
# content builder: Function1 invoked with the LX/0Ea row builder.
# Each side chat row is added the stock way, LX/0Ea A01(builder,
# rowLambda, key), exactly like the Settings general-rows lambda
# LX/090. HatchSection renders the rows inside the card Column and
# inserts dividers between them.
.class public final Lluvztroy/muse/share/ShareCardBuilder;
.super LX/76F;
.implements Lkotlin/jvm/functions/Function1;
.source ""

.method public constructor <init>()V
    .locals 1
    const/4 v0, 0x1
    invoke-direct {p0, v0}, LX/76F;-><init>(I)V
    return-void
.end method

.method public invoke(Ljava/lang/Object;)Ljava/lang/Object;
    .locals 4
    check-cast p1, LX/0Ea;
    invoke-static {}, Lluvztroy/muse/share/SharePicker;->rowCount()I
    move-result v1
    const/4 v0, 0x2
    :loop
    if-ge v0, v1, :done
    new-instance v2, Lluvztroy/muse/share/ShareCardRow;
    invoke-direct {v2, v0}, Lluvztroy/muse/share/ShareCardRow;-><init>(I)V
    const v3, 0x1a2b3e00
    add-int v3, v3, v0
    invoke-static {p1, v2, v3}, LX/0Ea;->A01(LX/0Ea;Ljava/lang/Object;I)V
    add-int/lit8 v0, v0, 0x1
    goto :loop
    :done
    sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
    return-object v0
.end method
