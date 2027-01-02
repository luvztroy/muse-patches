# Preview card content builder: one preview row inside the
# HatchSection card, added the stock way LX/0Ea A01(builder,
# rowLambda, key) like ShareCardBuilder.
.class public final Lluvztroy/muse/share/SharePreviewBuilder;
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
    .locals 2
    check-cast p1, LX/0Ea;
    new-instance v0, Lluvztroy/muse/share/SharePreviewRow;
    invoke-direct {v0}, Lluvztroy/muse/share/SharePreviewRow;-><init>()V
    const v1, 0x1a2b3e50
    invoke-static {p1, v0, v1}, LX/0Ea;->A01(LX/0Ea;Ljava/lang/Object;I)V
    sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
    return-object v0
.end method
