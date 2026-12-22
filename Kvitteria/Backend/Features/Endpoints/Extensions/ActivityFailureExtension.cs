using System.Linq.Expressions;
using Backend.Features.Persistence.Model;
using Kvitteria.Contracts.DTO;
namespace Backend.Features.Endpoints.Extensions;

public static class ActivityFailureDtoExtension
{
	/// <summary>A projection, like <see cref="ReceiptFailureDtoExtension.Projection"/>, so the mail text is never read.</summary>
	public static readonly Expression<Func<ReceiptIntake, ActivityFailureDto>> Projection = i =>
		new ActivityFailureDto(
			i.Id,
			// Spelled out rather than ToString(), which EF would have to translate through the converter.
			i.Source == IntakeSource.Upload ? nameof(IntakeSource.Upload) : nameof(IntakeSource.Mail),
			i.Subject,
			i.Error);
}
