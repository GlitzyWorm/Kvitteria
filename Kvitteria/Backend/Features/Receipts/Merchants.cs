using Backend.Features.Persistence;
using Backend.Features.Persistence.Model.Receipts;
using Microsoft.EntityFrameworkCore;
namespace Backend.Features.Receipts;

/// <summary>Turns a store name into the household's merchant, for ingestion and for a corrected store.</summary>
public static class Merchants
{
	/// <summary>
	/// Returns the tracked merchant with that name, or adds a new one. Case is ignored by the citext column,
	/// and an existing merchant keeps its spelling. Does not save.
	/// </summary>
	public static async Task<Merchant> ResolveAsync(KvitteriaDbContext dbContext, string name, CancellationToken ct)
	{
		Merchant? existing = await dbContext.Merchants.FirstOrDefaultAsync(m => m.Name == name, ct);

		if (existing != null)
			return existing;

		var merchant = new Merchant { Name = name };
		dbContext.Merchants.Add(merchant);

		return merchant;
	}
}
