using Backend.Features.Endpoints.Extensions;
using Backend.Features.Persistence;
using Backend.Features.Persistence.Model.Receipts;
using Kvitteria.Contracts.DTO;
using Microsoft.EntityFrameworkCore;
namespace Backend.Features.Endpoints;

static class MerchantEndpoints
{
	extension(RouteGroupBuilder app)
	{
		internal void MapMerchantEndpoints()
		{
			RouteGroupBuilder merchantGroup = app.MapGroup("/merchants");

			// GET /merchants
			merchantGroup.MapGet("/", async (KvitteriaDbContext dbContext, CancellationToken ct) => {
				             // Merchant rows outlive their receipts, so a misread store is left out once its
				             // last receipt has been corrected.
				             List<Merchant> merchants = await dbContext.Merchants
				                                                       .AsNoTracking()
				                                                       .Where(m => m.Name != "" && dbContext.Receipts.Any(r => r.MerchantId == m.Id))
				                                                       .OrderByDescending(m => dbContext.Receipts.Count(r => r.MerchantId == m.Id))
				                                                       .ThenBy(m => m.Name)
				                                                       .ToListAsync(ct);

				             return Results.Ok(merchants.Select(m => m.ToDto()).ToList());
			             })
			             .WithName("GetMerchants")
			             .Produces<List<MerchantDto>>();
		}
	}
}
