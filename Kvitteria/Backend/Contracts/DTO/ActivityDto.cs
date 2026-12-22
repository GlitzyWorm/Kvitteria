namespace Kvitteria.Contracts.DTO;

/// <summary>
/// What the pipeline produced since a cursor. <see cref="Cursor"/> is where the next request continues from.
/// Each list holds at most the newest 20, with how many were left out; the cursor passes those too. A request
/// without a cursor answers only <see cref="Cursor"/>, with both lists empty.
/// </summary>
public record ActivityDto(
	string Cursor,
	List<ActivityReceiptDto> Receipts,
	int ReceiptsOmitted,
	List<ActivityFailureDto> Failures,
	int FailuresOmitted,
	int UnassignedTotal
);

/// <summary>
/// A receipt stored since the cursor. <see cref="UnassignedLines"/> counts lines with no canonical item, and
/// <see cref="Reconciliation"/> is <c>Reconciled</c>, <c>Accepted</c> or <c>Unreconciled</c> as derived when the
/// request was read.
/// </summary>
public record ActivityReceiptDto(
	Guid Id,
	string Merchant,
	decimal GrandTotal,
	int UnassignedLines,
	string Reconciliation
);

/// <summary>
/// An intake that failed since the cursor and is still failed. <see cref="Source"/> is <c>Mail</c> or
/// <c>Upload</c>; an upload's <see cref="Subject"/> is empty, so the client writes its own label.
/// </summary>
public record ActivityFailureDto(
	Guid IntakeId,
	string Source,
	string Subject,
	string? Error
);
