.class public final Lluvztroy/muse/share/ShareContent;
.super LX/76F;
.implements LX/8Jh;
.source ""

.method public constructor <init>()V
    .locals 1
    const/4 v0, 0x3
    invoke-direct {p0, v0}, LX/76F;-><init>(I)V
    return-void
.end method

.method public invoke(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
    .locals 1
    check-cast p2, LX/3FH;
    invoke-static {p2}, Lluvztroy/muse/share/ShareSheetHelper;->content(LX/3FH;)V
    sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
    return-object v0
.end method
