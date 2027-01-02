# Main/New card content builder: the two fixed rows inside their
# own separate HatchSection card, added the stock way
# LX/0Ea A01(builder, rowLambda, key) like ShareCardBuilder.
.class public final Lluvztroy/muse/share/ShareFixedBuilder;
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
    .locals 3
    check-cast p1, LX/0Ea;
    const/4 v0, 0x0
    :loop
    const/4 v1, 0x2
    if-ge v0, v1, :done
    new-instance v1, Lluvztroy/muse/share/ShareFixedRow;
    invoke-direct {v1, v0}, Lluvztroy/muse/share/ShareFixedRow;-><init>(I)V
    const v2, 0x1a2b3e60
    add-int v2, v2, v0
    invoke-static {p1, v1, v2}, LX/0Ea;->A01(LX/0Ea;Ljava/lang/Object;I)V
    add-int/lit8 v0, v0, 0x1
    goto :loop
    :done
    sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
    return-object v0
.end method
