# One side chat row inside the HatchSection card. HatchSection
# invokes rows as LX/8Jh (ColumnScope receiver, composer, changed);
# receiver and changed are ignored, the stock menu row is emitted
# through ShareSheetHelper.cardRow (left-aligned, no icon
# reserve). Text-only, no icon.
.class public final Lluvztroy/muse/share/ShareCardRow;
.super LX/76F;
.implements LX/8Jh;
.source ""

.field private final index:I

.method public constructor <init>(I)V
    .locals 1
    iput p1, p0, Lluvztroy/muse/share/ShareCardRow;->index:I
    const/4 v0, 0x3
    invoke-direct {p0, v0}, LX/76F;-><init>(I)V
    return-void
.end method

.method public invoke(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
    .locals 1
    check-cast p2, LX/3FH;
    iget v0, p0, Lluvztroy/muse/share/ShareCardRow;->index:I
    invoke-static {p2, v0}, Lluvztroy/muse/share/ShareSheetHelper;->cardRow(LX/3FH;I)V
    sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
    return-object v0
.end method
