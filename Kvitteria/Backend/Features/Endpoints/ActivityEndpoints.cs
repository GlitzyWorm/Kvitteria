using Backend.Features.Activity;
using Backend.Features.Endpoints.Extensions;
using Backend.Features.Extraction;
using Backend.Features.Persistence;
using Backend.Features.Persistence.Model;
using Backend.Features.Persistence.Model.Receipts;
using Backend.Features.Receipts;
using Kvitteria.Contracts.DTO;
using Kvitteria.Contracts.Shared;
using Microsoft.EntityFrameworkCore;
namespace Backend.Features.Endpoints;

static class ActivityEndpoints
{
	/// <summary>Per list. The cursor still passes what was left out, so a long absence is one grouped answer.</summary>
	private const int MaxItems = 20;

	extension(RouteGroupBuilder app)
	{
		internal void MapActivityEndpoints()
		{
			// GET /activity?since=
			app.MapGet("/activity", async (KvitteriaDbContext dbContext, CancellationToken ct, string? since = null) => {
				   ActivityCursor bound = ActivityCursor.Bound(DateTime.UtcNow);

				   // Starting to listen is never told about the backlog.
				   if (since == null)
					   return Results.Ok(new ActivityDto(bound.ToString(), [], 0, [], 0, 0));

				   if (!ActivityCursor.TryParse(since, out ActivityCursor from))
					   return Results.Problem(statusCode:StatusCodes.Status400BadRequest, detail:"The activity cursor could not be read.");

				   DateTime lower = from.Utc;
				   DateTime upper = bound.Utc;

				   IQueryable<Receipt> receipts = dbContext.Receipts
				                                           .AsNoTracking()
				                                           .Where(r => r.CreatedAt > lower && r.CreatedAt <= upper);

				   int receiptCount = await receipts.CountAsync(ct);

				   var receiptRows = await receipts
				                           .OrderByDescending(r => r.CreatedAt)
				                           .ThenByDescending(r => r.Id)
				                           .Take(MaxItems)
				                           .Select(r => new {
					                           r.Id,
					                           Merchant = r.Merchant!.Name,
					                           r.GrandTotal,
					                           r.PantTotal,
					                           r.AcceptedDifference,
					                           LineSum = r.ReceiptLines.Sum(l => l.LineTotal),
					                           Unassigned = r.ReceiptLines.Count(l => l.CanonicalItemId == null)
				                           })
				                           .ToListAsync(ct);

				   decimal tolerance = receiptRows.Count > 0 ? await ReceiptReconciliation.ReadToleranceAsync(dbContext, ct) : 0;

				   List<ActivityReceiptDto> receiptDtos = receiptRows
				                                          .Select(r => new ActivityReceiptDto(
					                                          r.Id,
					                                          r.Merchant,
					                                          r.GrandTotal,
					                                          r.Unassigned,
					                                          ReceiptReconciliation.Classify(
						                                          Reconciliation.Delta(r.GrandTotal, r.LineSum, r.PantTotal),
						                                          tolerance,
						                                          r.AcceptedDifference).ToString()))
				                                          .ToList();

				   // A successful retry or a dismissal leaves no failed row, a second failure is stamped anew, and a
				   // refused retry restores the original stamp behind the cursor. Nothing else needs storing.
				   IQueryable<ReceiptIntake> failures = dbContext.ReceiptIntakes
				                                                 .AsNoTracking()
				                                                 .Where(i => i.Status == ReceiptStatus.Failed &&
				                                                             i.FailedAt > lower &&
				                                                             i.FailedAt <= upper);

				   int failureCount = await failures.CountAsync(ct);

				   List<ActivityFailureDto> failureDtos = await failures
				                                                .OrderByDescending(i => i.FailedAt)
				                                                .ThenByDescending(i => i.Id)
				                                                .Take(MaxItems)
				                                                .Select(ActivityFailureDtoExtension.Projection)
				                                                .ToListAsync(ct);

				   // The same count as GET /receipt-lines/unassigned/count.
				   int unassignedTotal = await dbContext.ReceiptLines.CountAsync(rl => rl.CanonicalItemId == null, ct);

				   return Results.Ok(new ActivityDto(
					   bound.ToString(),
					   receiptDtos,
					   receiptCount - receiptDtos.Count,
					   failureDtos,
					   failureCount - failureDtos.Count,
					   unassignedTotal));
			   })
			   .WithName("GetActivity")
			   .Produces<ActivityDto>()
			   .ProducesProblem(StatusCodes.Status400BadRequest);
		}
	}
}
