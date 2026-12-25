using Backend.Features.Persistence.Model.Receipts;
using Kvitteria.Contracts.DTO;

namespace Backend.Features.Endpoints.Extensions;

public static class MerchantDtoExtension
{
	public static MerchantDto ToDto(this Merchant merchant)
	{
		return new MerchantDto(
			merchant.Id,
			merchant.Name
		);
	}
}
